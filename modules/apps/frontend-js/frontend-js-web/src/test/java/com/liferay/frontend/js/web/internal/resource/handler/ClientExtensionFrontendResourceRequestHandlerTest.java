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
	@Override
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
			hashedFilesRegistry, _URI_DXP_JS, RandomTestUtil.randomString());
		mockDeployedFile(
			hashedFilesRegistry, _URI_JS, RandomTestUtil.randomString());

		FrontendResourceRequestHandler frontendResourceRequestHandler =
			_createJavaScriptHandler(hashedFilesRegistry);

		Assert.assertFalse(
			frontendResourceRequestHandler.canHandleRequest(
				mockHttpServletRequest("/", null)));
		Assert.assertFalse(
			frontendResourceRequestHandler.canHandleRequest(
				mockHttpServletRequest(_URI_DXP_JS, null)));
		Assert.assertTrue(
			frontendResourceRequestHandler.canHandleRequest(
				mockHttpServletRequest(_URI_JS, null)));
	}

	@Test
	public void testHandleRequest() throws Exception {
		HashedFilesRegistry hashedFilesRegistry = Mockito.mock(
			HashedFilesRegistry.class);

		mockDeployedFile(
			hashedFilesRegistry, _URI_CSS, RandomTestUtil.randomString());
		mockDeployedFile(
			hashedFilesRegistry, _URI_CSS_TOKENIZABLE,
			"body {background-image: url(@theme_image_path@/a.png)}");
		mockDeployedFile(
			hashedFilesRegistry, _URI_HASHED_CSS,
			RandomTestUtil.randomString());
		mockDeployedFile(
			hashedFilesRegistry, _URI_HASHED_JS, RandomTestUtil.randomString());
		mockDeployedFile(
			hashedFilesRegistry, _URI_JS, RandomTestUtil.randomString());
		mockDeployedFile(
			hashedFilesRegistry, _URI_JS_TRANSLATABLE,
			"export default f() {return Liferay.Language.get('portlet');}");
		mockDeployedFile(
			hashedFilesRegistry, _URI_MAP, RandomTestUtil.randomString());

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
			javaScriptFrontendResourceRequestHandler, _URI_HASHED_JS);
		_assertImmutable(
			styleSheetFrontendResourceRequestHandler, _URI_HASHED_CSS);

		// Tokenized CSS style sheets

		FrontendResource frontendResource =
			styleSheetFrontendResourceRequestHandler.handleRequest(
				mockHttpServletRequest(
					_URI_CSS_TOKENIZABLE,
					HashMapBuilder.put(
						"themeId", _THEME_ID
					).build()));

		Assert.assertEquals(
			StringBundler.concat("W/\"", _CONTENT_HASH, "-44795a18\""),
			frontendResource.getETag());
		Assert.assertFalse(frontendResource.isImmutable());
		Assert.assertEquals(
			_CLIENT_EXTENSION_CSS_STYLE_SHEETS_MAX_AGE,
			frontendResource.getMaxAge());

		// Translated JavaScript files

		frontendResource =
			javaScriptFrontendResourceRequestHandler.handleRequest(
				mockHttpServletRequest(_URI_JS_TRANSLATABLE, null));

		Assert.assertNull(frontendResource.getETag());
		Assert.assertFalse(frontendResource.isImmutable());
		Assert.assertEquals(
			_CLIENT_EXTENSION_JS_FILES_MAX_AGE, frontendResource.getMaxAge());
		Assert.assertTrue(frontendResource.isPrivate());
		Assert.assertFalse(frontendResource.isSendNoCache());

		// Unhashed files

		_assertRevalidated(
			javaScriptFrontendResourceRequestHandler, _URI_JS,
			ContentTypes.APPLICATION_JAVASCRIPT,
			_CLIENT_EXTENSION_JS_FILES_MAX_AGE);
		_assertRevalidated(
			mapFrontendResourceRequestHandler, _URI_MAP,
			ContentTypes.APPLICATION_JSON, _CLIENT_EXTENSION_JS_FILES_MAX_AGE);
		_assertRevalidated(
			styleSheetFrontendResourceRequestHandler, _URI_CSS,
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

		Assert.assertEquals("0123456789abcdef", frontendResource.getETag());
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
			"W/\"" + _CONTENT_HASH + "\"", frontendResource.getETag());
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
			clientExtensionFilesRegistry.getETag(
				Mockito.anyString(), Mockito.any())
		).thenReturn(
			"W/\"" + _CONTENT_HASH + "\""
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
		ThemeLocalService themeLocalService = Mockito.mock(
			ThemeLocalService.class);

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

		Mockito.when(
			themeLocalService.getTheme(COMPANY_ID, _THEME_ID)
		).thenReturn(
			theme
		);

		return themeLocalService;
	}

	private static final long _CLIENT_EXTENSION_CSS_STYLE_SHEETS_MAX_AGE = 20;

	private static final long _CLIENT_EXTENSION_JS_FILES_MAX_AGE = 10;

	private static final String _CONTENT_HASH = RandomTestUtil.randomString();

	private static final String _THEME_ID = "classic_WAR_classictheme";

	private static final String _URI_CSS =
		"/o/my-client-extension/css/main.css";

	private static final String _URI_CSS_TOKENIZABLE =
		"/o/my-client-extension/css/tokenizable.css";

	private static final String _URI_DXP_JS = "/o/frontend-js-web/index.js";

	private static final String _URI_HASHED_CSS =
		"/o/my-client-extension/css/main.0123456789abcdef.css";

	private static final String _URI_HASHED_JS =
		"/o/my-client-extension/js/main.0123456789abcdef.js";

	private static final String _URI_JS = "/o/my-client-extension/js/main.js";

	private static final String _URI_JS_TRANSLATABLE =
		"/o/my-client-extension/js/translatable.js";

	private static final String _URI_MAP =
		"/o/my-client-extension/js/main.js.map";

	private static final Pattern _defaultImmutableFilePattern = Pattern.compile(
		"[^/]+\\.([0-9a-f]{16,64})\\.[^./]+$");

	private MockedStatic<LocaleUtil> _localeUtilMockedStatic;

}