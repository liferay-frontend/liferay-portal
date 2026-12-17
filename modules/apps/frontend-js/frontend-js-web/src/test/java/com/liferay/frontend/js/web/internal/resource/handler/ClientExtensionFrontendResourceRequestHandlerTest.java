/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.frontend.js.web.internal.resource.handler;

import com.liferay.frontend.js.web.internal.hashed.files.ClientExtensionFilesRegistry;
import com.liferay.frontend.js.web.internal.resource.FrontendResource;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.configuration.module.configuration.ConfigurationProvider;
import com.liferay.portal.kernel.frontend.hashed.files.HashedFilesRegistry;
import com.liferay.portal.kernel.language.Language;
import com.liferay.portal.kernel.model.Theme;
import com.liferay.portal.kernel.portlet.PortletConfigFactory;
import com.liferay.portal.kernel.service.ThemeLocalService;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.util.ContentTypes;
import com.liferay.portal.kernel.util.HashMapBuilder;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.portal.test.rule.LiferayUnitTestRule;

import jakarta.servlet.http.HttpServletRequest;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;

import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.mockito.stubbing.Answer;

/**
 * @author Allen Ziegenfus
 */
public class ClientExtensionFrontendResourceRequestHandlerTest
	extends BaseFrontendResourceRequestHandlerTestCase {

	@ClassRule
	@Rule
	public static final LiferayUnitTestRule liferayUnitTestRule =
		LiferayUnitTestRule.INSTANCE;

	@Before
	public void setUp() {
		super.setUp();

		_localeUtilMockedStatic = Mockito.mockStatic(LocaleUtil.class);

		_localeUtilMockedStatic.when(
			() -> LocaleUtil.fromLanguageId(Mockito.anyString())
		).thenAnswer(
			(Answer<Locale>)invocationOnMock -> Locale.of(
				invocationOnMock.getArgument(0))
		);
	}

	@After
	public void tearDown() {
		if (_localeUtilMockedStatic != null) {
			_localeUtilMockedStatic.close();

			_localeUtilMockedStatic = null;
		}
	}

	@Test
	public void testCanHandleRequest() throws Exception {
		HashedFilesRegistry hashedFilesRegistry = Mockito.mock(
			HashedFilesRegistry.class);

		mockDeployedFile(
			hashedFilesRegistry, _DXP_JS_URI, RandomTestUtil.randomString());
		mockDeployedFile(
			hashedFilesRegistry, _JS_URI, RandomTestUtil.randomString());

		FrontendResourceRequestHandler frontendResourceRequestHandler =
			_createJavaScriptHandler(hashedFilesRegistry);

		Assert.assertFalse(
			frontendResourceRequestHandler.canHandleRequest(
				mockHttpServletRequest("/", null)));
		Assert.assertFalse(
			frontendResourceRequestHandler.canHandleRequest(
				mockHttpServletRequest(_DXP_JS_URI, null)));
		Assert.assertTrue(
			frontendResourceRequestHandler.canHandleRequest(
				mockHttpServletRequest(_JS_URI, null)));
	}

	@Test
	public void testHandleRequest() throws Exception {
		HashedFilesRegistry hashedFilesRegistry = Mockito.mock(
			HashedFilesRegistry.class);

		mockDeployedFile(
			hashedFilesRegistry, _CSS_URI, RandomTestUtil.randomString());
		mockDeployedFile(
			hashedFilesRegistry, _HASHED_CSS_URI,
			RandomTestUtil.randomString());
		mockDeployedFile(
			hashedFilesRegistry, _HASHED_JS_URI, RandomTestUtil.randomString());
		mockDeployedFile(
			hashedFilesRegistry, _JS_URI, RandomTestUtil.randomString());
		mockDeployedFile(
			hashedFilesRegistry, _MAP_URI, RandomTestUtil.randomString());
		mockDeployedFile(
			hashedFilesRegistry, _TOKENIZABLE_CSS_URI,
			"body {background-image: url(@theme_image_path@/a.png)}");
		mockDeployedFile(
			hashedFilesRegistry, _TRANSLATABLE_JS_URI,
			"export default f() {return Liferay.Language.get('portlet');}");

		FrontendResourceRequestHandler
			javaScriptFrontendResourceRequestHandler = _createJavaScriptHandler(
				hashedFilesRegistry);
		FrontendResourceRequestHandler mapFrontendResourceRequestHandler =
			new ClientExtensionHashedFileFrontendResourceRequestHandler(
				_mockClientExtensionFilesRegistry(),
				_mockConfigurationProvider(), ContentTypes.APPLICATION_JSON,
				".map", hashedFilesRegistry, mockPortal());
		FrontendResourceRequestHandler
			styleSheetFrontendResourceRequestHandler =
				new ClientExtensionStyleSheetFrontendResourceRequestHandler(
					_mockClientExtensionFilesRegistry(),
					_mockConfigurationProvider(), hashedFilesRegistry,
					mockPortal(), _mockThemeLocalService());

		// Hashed files

		_assertImmutable(
			javaScriptFrontendResourceRequestHandler, _HASHED_JS_URI);
		_assertImmutable(
			styleSheetFrontendResourceRequestHandler, _HASHED_CSS_URI);

		// Tokenized CSS style sheets

		FrontendResource frontendResource =
			styleSheetFrontendResourceRequestHandler.handleRequest(
				mockHttpServletRequest(
					_TOKENIZABLE_CSS_URI,
					HashMapBuilder.put(
						"themeId", _THEME_ID
					).build()));

		Assert.assertEquals(
			StringBundler.concat(
				"W/\"", Long.toHexString(LAST_MODIFIED), "-44795a18\""),
			frontendResource.getETag());
		Assert.assertFalse(frontendResource.isImmutable());
		Assert.assertEquals(
			_CLIENT_EXTENSION_CSS_STYLE_SHEETS_MAX_AGE,
			frontendResource.getMaxAge());

		// Translated JavaScript files

		frontendResource =
			javaScriptFrontendResourceRequestHandler.handleRequest(
				mockHttpServletRequest(_TRANSLATABLE_JS_URI, null));

		Assert.assertNull(frontendResource.getETag());
		Assert.assertFalse(frontendResource.isImmutable());
		Assert.assertEquals(
			_CLIENT_EXTENSION_JS_FILES_MAX_AGE, frontendResource.getMaxAge());
		Assert.assertTrue(frontendResource.isPrivate());
		Assert.assertFalse(frontendResource.isSendNoCache());

		// Unhashed files

		_assertRevalidated(
			javaScriptFrontendResourceRequestHandler, _JS_URI,
			ContentTypes.APPLICATION_JAVASCRIPT,
			_CLIENT_EXTENSION_JS_FILES_MAX_AGE);
		_assertRevalidated(
			mapFrontendResourceRequestHandler, _MAP_URI,
			ContentTypes.APPLICATION_JSON, _CLIENT_EXTENSION_JS_FILES_MAX_AGE);
		_assertRevalidated(
			styleSheetFrontendResourceRequestHandler, _CSS_URI,
			ContentTypes.TEXT_CSS, _CLIENT_EXTENSION_CSS_STYLE_SHEETS_MAX_AGE);
	}

	private void _assertImmutable(
			FrontendResourceRequestHandler frontendResourceRequestHandler,
			String requestURI)
		throws Exception {

		HttpServletRequest httpServletRequest = mockHttpServletRequest(
			requestURI, null);

		Assert.assertTrue(
			frontendResourceRequestHandler.canHandleRequest(
				httpServletRequest));

		FrontendResource frontendResource =
			frontendResourceRequestHandler.handleRequest(httpServletRequest);

		Assert.assertEquals(_HASH, frontendResource.getETag());
		Assert.assertTrue(frontendResource.isImmutable());
	}

	private void _assertRevalidated(
			FrontendResourceRequestHandler frontendResourceRequestHandler,
			String requestURI, String contentType, long maxAge)
		throws Exception {

		HttpServletRequest httpServletRequest = mockHttpServletRequest(
			requestURI, null);

		Assert.assertTrue(
			frontendResourceRequestHandler.canHandleRequest(
				httpServletRequest));

		FrontendResource frontendResource =
			frontendResourceRequestHandler.handleRequest(httpServletRequest);

		Assert.assertEquals(contentType, frontendResource.getContentType());
		Assert.assertEquals(
			"W/\"" + Long.toHexString(LAST_MODIFIED) + "\"",
			frontendResource.getETag());
		Assert.assertFalse(frontendResource.isImmutable());
		Assert.assertEquals(maxAge, frontendResource.getMaxAge());
		Assert.assertFalse(frontendResource.isPrivate());
		Assert.assertFalse(frontendResource.isSendNoCache());
	}

	private FrontendResourceRequestHandler _createJavaScriptHandler(
			HashedFilesRegistry hashedFilesRegistry)
		throws Exception {

		return new ClientExtensionJavaScriptFrontendResourceRequestHandler(
			_mockClientExtensionFilesRegistry(), _mockConfigurationProvider(),
			hashedFilesRegistry, _mockLanguage(), mockPortal(),
			Mockito.mock(PortletConfigFactory.class));
	}

	private ClientExtensionFilesRegistry _mockClientExtensionFilesRegistry() {
		ClientExtensionFilesRegistry clientExtensionFilesRegistry =
			Mockito.mock(ClientExtensionFilesRegistry.class);

		Mockito.when(
			clientExtensionFilesRegistry.getHash(
				Mockito.any(), Mockito.anyString())
		).thenAnswer(
			invocationOnMock -> {
				String fileURI = invocationOnMock.getArgument(1);

				Matcher matcher = _defaultImmutableFilePattern.matcher(fileURI);

				if (matcher.find()) {
					return matcher.group(1);
				}

				return null;
			}
		);

		Mockito.when(
			clientExtensionFilesRegistry.isClientExtensionFileURI(
				Mockito.anyString())
		).thenAnswer(
			invocationOnMock -> {
				String fileURI = invocationOnMock.getArgument(0);

				return fileURI.startsWith("/o/my-client-extension/");
			}
		);

		return clientExtensionFilesRegistry;
	}

	private ConfigurationProvider _mockConfigurationProvider()
		throws Exception {

		return mockConfigurationProvider(
			HashMapBuilder.<String, Object>put(
				"clientExtensionCSSStyleSheetsMaxAge",
				_CLIENT_EXTENSION_CSS_STYLE_SHEETS_MAX_AGE
			).put(
				"clientExtensionJSFilesMaxAge",
				_CLIENT_EXTENSION_JS_FILES_MAX_AGE
			).build());
	}

	private Language _mockLanguage() {
		Language language = Mockito.mock(Language.class);

		Mockito.when(
			language.getLanguageId(Mockito.any(HttpServletRequest.class))
		).thenReturn(
			"en_US"
		);

		return language;
	}

	private ThemeLocalService _mockThemeLocalService() throws Exception {
		Theme theme = Mockito.mock(Theme.class);

		Mockito.when(
			theme.getImagesPath()
		).thenReturn(
			"/images"
		);

		Mockito.when(
			theme.getStaticResourcePath()
		).thenReturn(
			"/o/classic-theme"
		);

		ThemeLocalService themeLocalService = Mockito.mock(
			ThemeLocalService.class);

		Mockito.when(
			themeLocalService.getTheme(COMPANY_ID, _THEME_ID)
		).thenReturn(
			theme
		);

		return themeLocalService;
	}

	private static final long _CLIENT_EXTENSION_CSS_STYLE_SHEETS_MAX_AGE = 20;

	private static final long _CLIENT_EXTENSION_JS_FILES_MAX_AGE = 10;

	private static final String _CSS_URI =
		"/o/my-client-extension/css/main.css";

	private static final String _DXP_JS_URI = "/o/frontend-js-web/index.js";

	private static final String _HASH = "0123456789abcdef";

	private static final String _HASHED_CSS_URI =
		"/o/my-client-extension/css/main.0123456789abcdef.css";

	private static final String _HASHED_JS_URI =
		"/o/my-client-extension/js/main.0123456789abcdef.js";

	private static final String _JS_URI = "/o/my-client-extension/js/main.js";

	private static final String _MAP_URI =
		"/o/my-client-extension/js/main.js.map";

	private static final String _THEME_ID = "classic_WAR_classictheme";

	private static final String _TOKENIZABLE_CSS_URI =
		"/o/my-client-extension/css/tokenizable.css";

	private static final String _TRANSLATABLE_JS_URI =
		"/o/my-client-extension/js/translatable.js";

	private static final Pattern _defaultImmutableFilePattern = Pattern.compile(
		"[^/]+\\.([0-9a-f]{16,64})\\.[^./]+$");

	private MockedStatic<LocaleUtil> _localeUtilMockedStatic;

}