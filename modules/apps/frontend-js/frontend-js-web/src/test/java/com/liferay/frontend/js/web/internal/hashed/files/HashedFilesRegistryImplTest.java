/**
 * SPDX-FileCopyrightText: (c) 2025 Liferay, Inc. https://liferay.com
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
import com.liferay.portal.kernel.frontend.hashed.files.CachingStrategy;
import com.liferay.portal.kernel.frontend.hashed.files.HashedFilesUtil;
import com.liferay.portal.kernel.test.ReflectionTestUtil;
import com.liferay.portal.kernel.test.util.FIPSModeTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.util.DigesterUtil;
import com.liferay.portal.kernel.util.HashMapBuilder;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.SetUtil;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.test.rule.LiferayUnitTestRule;

import jakarta.servlet.ServletContext;

import java.io.File;

import java.net.URI;
import java.net.URL;

import java.security.MessageDigest;

import java.util.HashMap;
import java.util.Map;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import org.mockito.Mockito;

import org.springframework.mock.web.MockHttpServletRequest;

/**
 * @author Iván Zaera Avellón
 */
public class HashedFilesRegistryImplTest {

	public static final LiferayUnitTestRule liferayUnitTestRule =
		LiferayUnitTestRule.INSTANCE;

	@Before
	public void setUp() {
		FrontendJSWebUtil.clearCache();
	}

	@Test
	public void testForEachServletContextHash() throws Exception {
		ServiceTrackerMap<String, HashedFilesRegistryImpl.DataBag>
			serviceTrackerMap = Mockito.mock(ServiceTrackerMap.class);

		String clientExtensionServletContextPath =
			"/o/" + RandomTestUtil.randomString();

		Mockito.when(
			serviceTrackerMap.getService(clientExtensionServletContextPath)
		).thenReturn(
			new HashedFilesRegistryImpl.DataBag(
				true, new HashMap<>(), null, Mockito.mock(ServletContext.class),
				RandomTestUtil.randomString())
		);

		String servletContextHash = RandomTestUtil.randomString();
		String servletContextName = RandomTestUtil.randomString();

		Mockito.when(
			serviceTrackerMap.getService("/o/" + servletContextName)
		).thenReturn(
			new HashedFilesRegistryImpl.DataBag(
				false,
				HashMapBuilder.put(
					"/o/" + servletContextName + "/main.css",
					HashedFilesUtil.addHash(
						"/o/" + servletContextName + "/main.css",
						FrontendJSWebTestUtil.randomHashedFileHash())
				).build(),
				null, Mockito.mock(ServletContext.class), servletContextHash)
		);

		Mockito.when(
			serviceTrackerMap.keySet()
		).thenReturn(
			SetUtil.fromArray(
				clientExtensionServletContextPath, "/o/" + servletContextName)
		);

		HashedFilesRegistryImpl hashedFilesRegistryImpl =
			new HashedFilesRegistryImpl();

		ReflectionTestUtil.setFieldValue(
			hashedFilesRegistryImpl, "_portal",
			_mockPortal(StringPool.BLANK, StringPool.BLANK));

		ReflectionTestUtil.setFieldValue(
			hashedFilesRegistryImpl, "_serviceTrackerMap", serviceTrackerMap);

		Map<String, String> servletContextHashes = new HashMap<>();

		hashedFilesRegistryImpl.forEachServletContextHash(
			servletContextHashes::put);

		Assert.assertEquals(
			servletContextHash, servletContextHashes.get(servletContextName));
		Assert.assertEquals(
			servletContextHashes.toString(), 1, servletContextHashes.size());
	}

	@Test
	public void testGetCachingStrategy() throws Exception {
		for (CachingStrategy cachingStrategy : CachingStrategy.values()) {
			Assert.assertEquals(
				cachingStrategy,
				_getCachingStrategy(cachingStrategy.getValue()));
		}

		_testGetCachingStrategyWhenValueIsInvalid();
	}

	@Test
	public void testGetHash() throws Exception {
		String clientExtensionHash =
			FrontendJSWebTestUtil.randomClientExtensionHash();
		String clientExtensionServletContextPath =
			"/o/" + RandomTestUtil.randomString();
		String hashedFileHash = FrontendJSWebTestUtil.randomHashedFileHash();
		String servletContextPath = "/o/" + RandomTestUtil.randomString();

		HashedFilesRegistryImpl hashedFilesRegistryImpl =
			_newClientExtensionHashedFilesRegistryImpl(
				null, Mockito.mock(ServletContext.class),
				clientExtensionServletContextPath,
				_DEFAULT_CLIENT_EXTENSION_IMMUTABLE_FILE_PATTERN,
				servletContextPath);

		// Client extension

		Assert.assertEquals(
			clientExtensionHash,
			hashedFilesRegistryImpl.getHash(
				new MockHttpServletRequest(),
				StringBundler.concat(
					clientExtensionServletContextPath, "/main.",
					clientExtensionHash, ".js")));
		Assert.assertEquals(
			hashedFileHash,
			hashedFilesRegistryImpl.getHash(
				new MockHttpServletRequest(),
				HashedFilesUtil.addHash(
					clientExtensionServletContextPath + "/main.js",
					hashedFileHash)));
		Assert.assertEquals(
			clientExtensionHash,
			hashedFilesRegistryImpl.getHash(
				new MockHttpServletRequest(),
				StringBundler.concat(
					clientExtensionServletContextPath, "/js/main.",
					clientExtensionHash, ".js")));
		Assert.assertNull(
			hashedFilesRegistryImpl.getHash(
				new MockHttpServletRequest(),
				clientExtensionServletContextPath + "/main.js"));
		Assert.assertNull(
			hashedFilesRegistryImpl.getHash(
				new MockHttpServletRequest(),
				StringBundler.concat(
					clientExtensionServletContextPath, "/main.",
					StringUtil.toUpperCase(clientExtensionHash), ".js")));

		// Client extension pattern with a group

		hashedFilesRegistryImpl = _newClientExtensionHashedFilesRegistryImpl(
			"^assets/.+-([A-Za-z0-9]{8})\\.js$",
			Mockito.mock(ServletContext.class),
			clientExtensionServletContextPath,
			_DEFAULT_CLIENT_EXTENSION_IMMUTABLE_FILE_PATTERN,
			servletContextPath);

		String hash = RandomTestUtil.randomString(8);

		Assert.assertEquals(
			hash,
			hashedFilesRegistryImpl.getHash(
				new MockHttpServletRequest(),
				StringBundler.concat(
					clientExtensionServletContextPath, "/assets/main-", hash,
					".js")));
		Assert.assertNull(
			hashedFilesRegistryImpl.getHash(
				new MockHttpServletRequest(),
				StringBundler.concat(
					clientExtensionServletContextPath, "/main-", hash, ".js")));

		Assert.assertNull(
			hashedFilesRegistryImpl.getHash(
				new MockHttpServletRequest(),
				StringBundler.concat(
					clientExtensionServletContextPath, "/main.",
					clientExtensionHash, ".js")));

		// Client extension pattern without a group

		File file = File.createTempFile("main", ".js");

		try {
			String fileName = RandomTestUtil.randomString() + ".js";
			ServletContext servletContext = Mockito.mock(ServletContext.class);
			URI uri = file.toURI();

			Mockito.when(
				servletContext.getResource("/assets/" + fileName)
			).thenReturn(
				uri.toURL()
			);

			hashedFilesRegistryImpl =
				_newClientExtensionHashedFilesRegistryImpl(
					"^assets/.+", servletContext,
					clientExtensionServletContextPath,
					_DEFAULT_CLIENT_EXTENSION_IMMUTABLE_FILE_PATTERN,
					servletContextPath);

			Assert.assertEquals(
				Long.toHexString(file.lastModified()),
				hashedFilesRegistryImpl.getHash(
					new MockHttpServletRequest(),
					StringBundler.concat(
						clientExtensionServletContextPath, "/assets/",
						fileName)));
			Assert.assertNull(
				hashedFilesRegistryImpl.getHash(
					new MockHttpServletRequest(),
					StringBundler.concat(
						clientExtensionServletContextPath, "/assets/",
						RandomTestUtil.randomString(), ".js")));
			Assert.assertNull(
				hashedFilesRegistryImpl.getHash(
					new MockHttpServletRequest(),
					clientExtensionServletContextPath + "/" + fileName));
		}
		finally {
			file.delete();
		}

		// Empty client extension pattern

		hashedFilesRegistryImpl = _newClientExtensionHashedFilesRegistryImpl(
			StringPool.BLANK, Mockito.mock(ServletContext.class),
			clientExtensionServletContextPath,
			_DEFAULT_CLIENT_EXTENSION_IMMUTABLE_FILE_PATTERN,
			servletContextPath);

		Assert.assertNull(
			hashedFilesRegistryImpl.getHash(
				new MockHttpServletRequest(),
				StringBundler.concat(
					clientExtensionServletContextPath, "/main.",
					clientExtensionHash, ".js")));

		// Invalid patterns

		_assertGetHashIsNull(
			clientExtensionHash, clientExtensionServletContextPath, "[",
			servletContextPath);
		_assertGetHashIsNull(
			clientExtensionHash, clientExtensionServletContextPath,
			StringPool.BLANK, servletContextPath);
		_assertGetHashIsNull(
			clientExtensionHash, clientExtensionServletContextPath, null,
			servletContextPath);

		// Other servlet context

		Assert.assertNull(
			hashedFilesRegistryImpl.getHash(
				new MockHttpServletRequest(),
				StringBundler.concat(
					servletContextPath, "/main.", clientExtensionHash, ".js")));
		Assert.assertEquals(
			hashedFileHash,
			hashedFilesRegistryImpl.getHash(
				new MockHttpServletRequest(),
				HashedFilesUtil.addHash(
					servletContextPath + "/main.js", hashedFileHash)));
	}

	@Test
	public void testGetResource() throws Exception {

		// Nonroot context plus proxy setup

		HashedFilesRegistryImpl hashedFilesRegistryImpl =
			_newHashedFilesRegistryImpl(
				"/dxp", "/liferay", "/dxp/o/frontend-js-web");

		Assert.assertNotNull(
			hashedFilesRegistryImpl.getResource(
				"/dxp/o/frontend-js-web/main.css"));

		// Nonroot context setup

		hashedFilesRegistryImpl = _newHashedFilesRegistryImpl(
			"/dxp", StringPool.BLANK, "/dxp/o/frontend-js-web");

		Assert.assertNotNull(
			hashedFilesRegistryImpl.getResource(
				"/dxp/o/frontend-js-web/main.css"));

		// Proxy setup

		hashedFilesRegistryImpl = _newHashedFilesRegistryImpl(
			StringPool.BLANK, "/liferay", "/o/frontend-js-web");

		Assert.assertNotNull(
			hashedFilesRegistryImpl.getResource("/o/frontend-js-web/main.css"));

		// Vanilla setup

		hashedFilesRegistryImpl = _newHashedFilesRegistryImpl(
			StringPool.BLANK, StringPool.BLANK, "/o/frontend-js-web");

		Assert.assertNotNull(
			hashedFilesRegistryImpl.getResource("/o/frontend-js-web/main.css"));
	}

	@Test
	public void testGetServletContextHash() throws Exception {
		Map<String, String> hashedFileURIs = HashMapBuilder.put(
			"/o/frontend-js-web/main.css",
			HashedFilesUtil.addHash(
				"/o/frontend-js-web/main.css", RandomTestUtil.randomString())
		).build();

		FIPSModeTestUtil.assertAlgorithmSwitch(
			DigesterUtil.MD5, MessageDigest.class, DigesterUtil.SHA_256,
			MessageDigest::getInstance,
			() -> ReflectionTestUtil.invoke(
				new HashedFilesRegistryImpl(), "_getServletContextHash",
				new Class<?>[] {Map.class}, hashedFileURIs));
	}

	@Test
	public void testIsClientExtensionFileURI() throws Exception {
		String clientExtensionServletContextPath =
			"/o/" + RandomTestUtil.randomString();
		String servletContextPath = "/o/" + RandomTestUtil.randomString();

		HashedFilesRegistryImpl hashedFilesRegistryImpl =
			_newClientExtensionHashedFilesRegistryImpl(
				null, Mockito.mock(ServletContext.class),
				clientExtensionServletContextPath,
				_DEFAULT_CLIENT_EXTENSION_IMMUTABLE_FILE_PATTERN,
				servletContextPath);

		Assert.assertTrue(
			hashedFilesRegistryImpl.isClientExtensionFileURI(
				clientExtensionServletContextPath + "/js/main.js"));
		Assert.assertFalse(
			hashedFilesRegistryImpl.isClientExtensionFileURI(
				servletContextPath + "/js/main.js"));
		Assert.assertFalse(
			hashedFilesRegistryImpl.isClientExtensionFileURI(
				"/o/" + RandomTestUtil.randomString() + "/js/main.js"));
	}

	private void _assertGetHashIsNull(
			String clientExtensionHash,
			String clientExtensionServletContextPath,
			String defaultClientExtensionImmutableFilePattern,
			String servletContextPath)
		throws Exception {

		HashedFilesRegistryImpl hashedFilesRegistryImpl =
			_newClientExtensionHashedFilesRegistryImpl(
				null, Mockito.mock(ServletContext.class),
				clientExtensionServletContextPath,
				defaultClientExtensionImmutableFilePattern, servletContextPath);

		Assert.assertNull(
			defaultClientExtensionImmutableFilePattern,
			hashedFilesRegistryImpl.getHash(
				new MockHttpServletRequest(),
				StringBundler.concat(
					clientExtensionServletContextPath, "/main.",
					clientExtensionHash, ".js")));
	}

	private CachingStrategy _getCachingStrategy(String value) throws Exception {
		HashedFilesRegistryImpl hashedFilesRegistryImpl =
			new HashedFilesRegistryImpl();

		ConfigurationProvider configurationProvider = Mockito.mock(
			ConfigurationProvider.class);

		FrontendCachingConfiguration frontendCachingConfiguration =
			Mockito.mock(FrontendCachingConfiguration.class);

		Mockito.when(
			frontendCachingConfiguration.cachingStrategy()
		).thenReturn(
			value
		);

		Mockito.when(
			configurationProvider.getCompanyConfiguration(
				Mockito.eq(FrontendCachingConfiguration.class),
				Mockito.anyLong())
		).thenReturn(
			frontendCachingConfiguration
		);

		ReflectionTestUtil.setFieldValue(
			hashedFilesRegistryImpl, "_configurationProvider",
			configurationProvider);

		ReflectionTestUtil.setFieldValue(
			hashedFilesRegistryImpl, "_portal", Mockito.mock(Portal.class));

		return hashedFilesRegistryImpl.getCachingStrategy(
			new MockHttpServletRequest());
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

	private ServiceTrackerMap<String, HashedFilesRegistryImpl.DataBag>
			_mockServiceTrackerMap(String servletContextPath)
		throws Exception {

		ServiceTrackerMap<String, HashedFilesRegistryImpl.DataBag>
			serviceTrackerMap = Mockito.mock(ServiceTrackerMap.class);

		ServletContext servletContext = Mockito.mock(ServletContext.class);

		Mockito.when(
			servletContext.getResource("/main.css")
		).thenReturn(
			Mockito.mock(URL.class)
		);

		Mockito.when(
			serviceTrackerMap.getService(servletContextPath)
		).thenReturn(
			new HashedFilesRegistryImpl.DataBag(
				false,
				HashMapBuilder.put(
					"/main.css",
					HashedFilesUtil.addHash(
						"/main.css",
						FrontendJSWebTestUtil.randomHashedFileHash())
				).build(),
				null, servletContext, null)
		);

		return serviceTrackerMap;
	}

	private HashedFilesRegistryImpl _newClientExtensionHashedFilesRegistryImpl(
			String clientExtensionImmutableFilePattern,
			ServletContext clientExtensionServletContext,
			String clientExtensionServletContextPath,
			String defaultClientExtensionImmutableFilePattern,
			String servletContextPath)
		throws Exception {

		FrontendJSWebUtil.clearCache();

		HashedFilesRegistryImpl hashedFilesRegistryImpl =
			new HashedFilesRegistryImpl();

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

		ReflectionTestUtil.setFieldValue(
			hashedFilesRegistryImpl, "_configurationProvider",
			configurationProvider);

		ReflectionTestUtil.setFieldValue(
			hashedFilesRegistryImpl, "_portal",
			_mockPortal(StringPool.BLANK, StringPool.BLANK));

		ServiceTrackerMap<String, HashedFilesRegistryImpl.DataBag>
			serviceTrackerMap = Mockito.mock(ServiceTrackerMap.class);

		Mockito.when(
			serviceTrackerMap.getService(clientExtensionServletContextPath)
		).thenReturn(
			new HashedFilesRegistryImpl.DataBag(
				true, new HashMap<>(), clientExtensionImmutableFilePattern,
				clientExtensionServletContext, null)
		);

		Mockito.when(
			serviceTrackerMap.getService(servletContextPath)
		).thenReturn(
			new HashedFilesRegistryImpl.DataBag(
				false, new HashMap<>(), null,
				Mockito.mock(ServletContext.class), null)
		);

		ReflectionTestUtil.setFieldValue(
			hashedFilesRegistryImpl, "_serviceTrackerMap", serviceTrackerMap);

		return hashedFilesRegistryImpl;
	}

	private HashedFilesRegistryImpl _newHashedFilesRegistryImpl(
			String contextPath, String proxyPath, String servletContextPath)
		throws Exception {

		HashedFilesRegistryImpl hashedFilesRegistryImpl =
			new HashedFilesRegistryImpl();

		ReflectionTestUtil.setFieldValue(
			hashedFilesRegistryImpl, "_portal",
			_mockPortal(contextPath, proxyPath));
		ReflectionTestUtil.setFieldValue(
			hashedFilesRegistryImpl, "_serviceTrackerMap",
			_mockServiceTrackerMap(servletContextPath));

		return hashedFilesRegistryImpl;
	}

	private void _testGetCachingStrategyWhenValueIsInvalid() throws Exception {
		for (String value :
				new String[] {
					null, StringPool.BLANK, RandomTestUtil.randomString()
				}) {

			Assert.assertEquals(
				CachingStrategy.DO_NOT_USE_HASHES, _getCachingStrategy(value));
		}
	}

	private static final String
		_DEFAULT_CLIENT_EXTENSION_IMMUTABLE_FILE_PATTERN =
			"^(?:.*/)?[^/]+\\.([0-9a-f]{16,64})\\.[^./]+$";

}