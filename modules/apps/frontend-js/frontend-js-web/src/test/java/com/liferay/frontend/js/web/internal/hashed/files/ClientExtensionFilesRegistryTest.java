/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.frontend.js.web.internal.hashed.files;

import com.liferay.frontend.js.web.internal.configuration.FrontendCachingConfiguration;
import com.liferay.frontend.js.web.internal.util.FrontendJSWebUtil;
import com.liferay.frontend.js.web.test.util.FrontendJSWebTestUtil;
import com.liferay.osgi.service.tracker.collections.map.ServiceTrackerMap;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.configuration.module.configuration.ConfigurationProvider;
import com.liferay.portal.kernel.frontend.hashed.files.HashedFilesUtil;
import com.liferay.portal.kernel.test.ReflectionTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Time;
import com.liferay.portal.test.rule.LiferayUnitTestRule;

import jakarta.servlet.ServletContext;

import java.io.File;

import java.net.URI;
import java.net.URL;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import java.security.MessageDigest;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import org.mockito.Mockito;

import org.osgi.framework.BundleContext;
import org.osgi.framework.Filter;

import org.springframework.mock.web.MockHttpServletRequest;

/**
 * @author Allen Ziegenfus
 */
public class ClientExtensionFilesRegistryTest {

	public static final LiferayUnitTestRule liferayUnitTestRule =
		LiferayUnitTestRule.INSTANCE;

	@Before
	public void setUp() {
		FrontendJSWebUtil.clearCache();
	}

	@Test
	public void testGetETag() throws Exception {
		String clientExtensionServletContextPath =
			"/o/" + RandomTestUtil.randomString();
		File file = File.createTempFile("main", ".js");

		try {
			String content = RandomTestUtil.randomString();

			Files.writeString(file.toPath(), content);

			URI uri = file.toURI();

			URL url = uri.toURL();

			ClientExtensionFilesRegistry clientExtensionFilesRegistry =
				_newClientExtensionFilesRegistry(
					null, Mockito.mock(ServletContext.class),
					clientExtensionServletContextPath,
					_DEFAULT_CLIENT_EXTENSION_IMMUTABLE_FILE_PATTERN);

			String fileURI = clientExtensionServletContextPath + "/main.js";

			String eTag = clientExtensionFilesRegistry.getETag(fileURI, url);

			Assert.assertEquals("W/\"" + _sha256(content) + "\"", eTag);

			// Same content with another last modified time, as on another node

			Assert.assertTrue(
				file.setLastModified(file.lastModified() - Time.HOUR));
			Assert.assertEquals(
				eTag, clientExtensionFilesRegistry.getETag(fileURI, url));

			// Changed content

			content = RandomTestUtil.randomString();

			Files.writeString(file.toPath(), content);

			Assert.assertTrue(
				file.setLastModified(file.lastModified() + Time.HOUR));
			Assert.assertEquals(
				"W/\"" + _sha256(content) + "\"",
				clientExtensionFilesRegistry.getETag(fileURI, url));

			// Not a client extension

			Assert.assertNull(
				clientExtensionFilesRegistry.getETag(
					"/o/" + RandomTestUtil.randomString() + "/main.js", url));
		}
		finally {
			file.delete();
		}
	}

	@Test
	public void testGetHash() throws Exception {
		String clientExtensionHash =
			FrontendJSWebTestUtil.randomClientExtensionHash();
		String clientExtensionServletContextPath =
			"/o/" + RandomTestUtil.randomString();
		String hashedFileHash = FrontendJSWebTestUtil.randomHashedFileHash();
		String servletContextPath = "/o/" + RandomTestUtil.randomString();

		ClientExtensionFilesRegistry clientExtensionFilesRegistry =
			_newClientExtensionFilesRegistry(
				null, Mockito.mock(ServletContext.class),
				clientExtensionServletContextPath,
				_DEFAULT_CLIENT_EXTENSION_IMMUTABLE_FILE_PATTERN);

		// Client extension

		Assert.assertEquals(
			clientExtensionHash,
			clientExtensionFilesRegistry.getHash(
				new MockHttpServletRequest(),
				StringBundler.concat(
					clientExtensionServletContextPath, "/main.",
					clientExtensionHash, ".js")));
		Assert.assertEquals(
			hashedFileHash,
			clientExtensionFilesRegistry.getHash(
				new MockHttpServletRequest(),
				HashedFilesUtil.addHash(
					clientExtensionServletContextPath + "/main.js",
					hashedFileHash)));
		Assert.assertEquals(
			clientExtensionHash,
			clientExtensionFilesRegistry.getHash(
				new MockHttpServletRequest(),
				StringBundler.concat(
					clientExtensionServletContextPath, "/js/main.",
					clientExtensionHash, ".js")));
		Assert.assertNull(
			clientExtensionFilesRegistry.getHash(
				new MockHttpServletRequest(),
				clientExtensionServletContextPath + "/main.js"));
		Assert.assertNull(
			clientExtensionFilesRegistry.getHash(
				new MockHttpServletRequest(),
				StringBundler.concat(
					clientExtensionServletContextPath, "/main.",
					StringUtil.toUpperCase(clientExtensionHash), ".js")));

		// Client extension pattern with a group

		clientExtensionFilesRegistry = _newClientExtensionFilesRegistry(
			"^assets/.+-([A-Za-z0-9]{8})\\.js$",
			Mockito.mock(ServletContext.class),
			clientExtensionServletContextPath,
			_DEFAULT_CLIENT_EXTENSION_IMMUTABLE_FILE_PATTERN);

		String hash = RandomTestUtil.randomString(8);

		Assert.assertEquals(
			hash,
			clientExtensionFilesRegistry.getHash(
				new MockHttpServletRequest(),
				StringBundler.concat(
					clientExtensionServletContextPath, "/assets/main-", hash,
					".js")));
		Assert.assertNull(
			clientExtensionFilesRegistry.getHash(
				new MockHttpServletRequest(),
				StringBundler.concat(
					clientExtensionServletContextPath, "/main-", hash, ".js")));

		Assert.assertNull(
			clientExtensionFilesRegistry.getHash(
				new MockHttpServletRequest(),
				StringBundler.concat(
					clientExtensionServletContextPath, "/main.",
					clientExtensionHash, ".js")));

		// Client extension pattern without a group

		File file = File.createTempFile("main", ".js");

		try {
			String content = RandomTestUtil.randomString();

			Files.writeString(file.toPath(), content);

			String fileName = RandomTestUtil.randomString() + ".js";
			ServletContext servletContext = Mockito.mock(ServletContext.class);
			URI uri = file.toURI();

			Mockito.when(
				servletContext.getResource("/assets/" + fileName)
			).thenReturn(
				uri.toURL()
			);

			clientExtensionFilesRegistry = _newClientExtensionFilesRegistry(
				"^assets/.+", servletContext, clientExtensionServletContextPath,
				_DEFAULT_CLIENT_EXTENSION_IMMUTABLE_FILE_PATTERN);

			Assert.assertEquals(
				_sha256(content),
				clientExtensionFilesRegistry.getHash(
					new MockHttpServletRequest(),
					StringBundler.concat(
						clientExtensionServletContextPath, "/assets/",
						fileName)));
			Assert.assertNull(
				clientExtensionFilesRegistry.getHash(
					new MockHttpServletRequest(),
					StringBundler.concat(
						clientExtensionServletContextPath, "/assets/",
						RandomTestUtil.randomString(), ".js")));
			Assert.assertNull(
				clientExtensionFilesRegistry.getHash(
					new MockHttpServletRequest(),
					clientExtensionServletContextPath + "/" + fileName));
		}
		finally {
			file.delete();
		}

		// Empty client extension pattern

		clientExtensionFilesRegistry = _newClientExtensionFilesRegistry(
			StringPool.BLANK, Mockito.mock(ServletContext.class),
			clientExtensionServletContextPath,
			_DEFAULT_CLIENT_EXTENSION_IMMUTABLE_FILE_PATTERN);

		Assert.assertNull(
			clientExtensionFilesRegistry.getHash(
				new MockHttpServletRequest(),
				StringBundler.concat(
					clientExtensionServletContextPath, "/main.",
					clientExtensionHash, ".js")));

		// Invalid patterns

		_assertGetHashIsNull(
			clientExtensionHash, clientExtensionServletContextPath, "[");
		_assertGetHashIsNull(
			clientExtensionHash, clientExtensionServletContextPath,
			StringPool.BLANK);
		_assertGetHashIsNull(
			clientExtensionHash, clientExtensionServletContextPath, null);

		// Other servlet context

		Assert.assertNull(
			clientExtensionFilesRegistry.getHash(
				new MockHttpServletRequest(),
				StringBundler.concat(
					servletContextPath, "/main.", clientExtensionHash, ".js")));
		Assert.assertEquals(
			hashedFileHash,
			clientExtensionFilesRegistry.getHash(
				new MockHttpServletRequest(),
				HashedFilesUtil.addHash(
					servletContextPath + "/main.js", hashedFileHash)));
	}

	@Test
	public void testIsClientExtensionFileURI() throws Exception {
		String clientExtensionServletContextPath =
			"/o/" + RandomTestUtil.randomString();
		String servletContextPath = "/o/" + RandomTestUtil.randomString();

		ClientExtensionFilesRegistry clientExtensionFilesRegistry =
			_newClientExtensionFilesRegistry(
				null, Mockito.mock(ServletContext.class),
				clientExtensionServletContextPath,
				_DEFAULT_CLIENT_EXTENSION_IMMUTABLE_FILE_PATTERN);

		Assert.assertTrue(
			clientExtensionFilesRegistry.isClientExtensionFileURI(
				clientExtensionServletContextPath + "/js/main.js"));
		Assert.assertFalse(
			clientExtensionFilesRegistry.isClientExtensionFileURI(
				servletContextPath + "/js/main.js"));
		Assert.assertFalse(
			clientExtensionFilesRegistry.isClientExtensionFileURI(
				"/o/" + RandomTestUtil.randomString() + "/js/main.js"));
	}

	private void _assertGetHashIsNull(
			String clientExtensionHash,
			String clientExtensionServletContextPath,
			String defaultClientExtensionImmutableFilePattern)
		throws Exception {

		ClientExtensionFilesRegistry clientExtensionFilesRegistry =
			_newClientExtensionFilesRegistry(
				null, Mockito.mock(ServletContext.class),
				clientExtensionServletContextPath,
				defaultClientExtensionImmutableFilePattern);

		Assert.assertNull(
			defaultClientExtensionImmutableFilePattern,
			clientExtensionFilesRegistry.getHash(
				new MockHttpServletRequest(),
				StringBundler.concat(
					clientExtensionServletContextPath, "/main.",
					clientExtensionHash, ".js")));
	}

	private Portal _mockPortal(String contextPath, String proxyPath)
		throws Exception {

		Portal portal = Mockito.mock(Portal.class);

		Mockito.when(
			portal.getCDNHost(Mockito.any())
		).thenReturn(
			StringPool.BLANK
		);

		Mockito.when(
			portal.getPathContext()
		).thenReturn(
			proxyPath + contextPath
		);

		Mockito.when(
			portal.getPathProxy()
		).thenReturn(
			proxyPath
		);

		return portal;
	}

	private ClientExtensionFilesRegistry _newClientExtensionFilesRegistry(
			String clientExtensionImmutableFilePattern,
			ServletContext clientExtensionServletContext,
			String clientExtensionServletContextPath,
			String defaultClientExtensionImmutableFilePattern)
		throws Exception {

		FrontendJSWebUtil.clearCache();

		ConfigurationProvider configurationProvider = Mockito.mock(
			ConfigurationProvider.class);

		FrontendCachingConfiguration frontendCachingConfiguration =
			Mockito.mock(FrontendCachingConfiguration.class);

		Mockito.when(
			frontendCachingConfiguration.clientExtensionImmutableFilePattern()
		).thenReturn(
			defaultClientExtensionImmutableFilePattern
		);

		Mockito.when(
			configurationProvider.getCompanyConfiguration(
				Mockito.eq(FrontendCachingConfiguration.class),
				Mockito.anyLong())
		).thenReturn(
			frontendCachingConfiguration
		);

		BundleContext bundleContext = Mockito.mock(BundleContext.class);

		Mockito.when(
			bundleContext.createFilter(Mockito.anyString())
		).thenReturn(
			Mockito.mock(Filter.class)
		);

		ClientExtensionFilesRegistry clientExtensionFilesRegistry =
			new ClientExtensionFilesRegistry(
				bundleContext, configurationProvider,
				_mockPortal(StringPool.BLANK, StringPool.BLANK));

		ServiceTrackerMap<String, ClientExtensionFilesRegistry.DataBag>
			serviceTrackerMap = Mockito.mock(ServiceTrackerMap.class);

		Mockito.when(
			serviceTrackerMap.getService(clientExtensionServletContextPath)
		).thenReturn(
			new ClientExtensionFilesRegistry.DataBag(
				clientExtensionImmutableFilePattern,
				clientExtensionServletContext)
		);

		ReflectionTestUtil.setFieldValue(
			clientExtensionFilesRegistry, "_serviceTrackerMap",
			serviceTrackerMap);

		return clientExtensionFilesRegistry;
	}

	private String _sha256(String content) throws Exception {
		MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");

		return StringUtil.bytesToHexString(
			messageDigest.digest(content.getBytes(StandardCharsets.UTF_8)));
	}

	private static final String
		_DEFAULT_CLIENT_EXTENSION_IMMUTABLE_FILE_PATTERN =
			"^(?:.*/)?[^/]+\\.([0-9a-f]{16,64})\\.[^./]+$";

}