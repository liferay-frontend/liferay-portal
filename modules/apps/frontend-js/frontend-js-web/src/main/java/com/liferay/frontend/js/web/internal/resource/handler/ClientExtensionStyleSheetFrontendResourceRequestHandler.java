/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.frontend.js.web.internal.resource.handler;

import com.liferay.frontend.js.web.internal.configuration.FrontendCachingConfiguration;
import com.liferay.frontend.js.web.internal.hashed.files.ClientExtensionFilesRegistry;
import com.liferay.frontend.js.web.internal.util.FrontendResourceUtil;
import com.liferay.portal.configuration.module.configuration.ConfigurationProvider;
import com.liferay.portal.kernel.frontend.hashed.files.HashedFilesRegistry;
import com.liferay.portal.kernel.service.ThemeLocalService;
import com.liferay.portal.kernel.util.Portal;

import jakarta.servlet.http.HttpServletRequest;

import java.net.URL;

/**
 * @author Allen Ziegenfus
 */
public class ClientExtensionStyleSheetFrontendResourceRequestHandler
	extends StyleSheetFrontendResourceRequestHandler {

	public ClientExtensionStyleSheetFrontendResourceRequestHandler(
		ClientExtensionFilesRegistry clientExtensionFilesRegistry,
		ConfigurationProvider configurationProvider,
		HashedFilesRegistry hashedFilesRegistry, Portal portal,
		ThemeLocalService themeLocalService) {

		super(
			configurationProvider, hashedFilesRegistry, portal,
			themeLocalService);

		_clientExtensionFilesRegistry = clientExtensionFilesRegistry;
	}

	@Override
	public boolean canHandleRequest(HttpServletRequest httpServletRequest) {
		if (super.canHandleRequest(httpServletRequest) &&
			_clientExtensionFilesRegistry.isClientExtensionFileURI(
				httpServletRequest.getRequestURI())) {

			return true;
		}

		return false;
	}

	@Override
	protected String getETag(
		HttpServletRequest httpServletRequest, String requestURI, URL url) {

		String eTag = super.getETag(httpServletRequest, requestURI, url);

		if (eTag == null) {
			eTag = _clientExtensionFilesRegistry.getHash(
				httpServletRequest, requestURI);
		}

		if (eTag == null) {
			eTag = FrontendResourceUtil.getLastModifiedETag(url);
		}

		return eTag;
	}

	@Override
	protected String getHash(
		HttpServletRequest httpServletRequest, String requestURI) {

		return _clientExtensionFilesRegistry.getHash(
			httpServletRequest, requestURI);
	}

	@Override
	protected long getMaxAge(
		FrontendCachingConfiguration frontendCachingConfiguration,
		boolean tokenized) {

		return frontendCachingConfiguration.
			clientExtensionCSSStyleSheetsMaxAge();
	}

	@Override
	protected boolean isSendNoCache(
		FrontendCachingConfiguration frontendCachingConfiguration,
		boolean tokenized) {

		return false;
	}

	private final ClientExtensionFilesRegistry _clientExtensionFilesRegistry;

}