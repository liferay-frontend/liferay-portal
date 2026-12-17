/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.frontend.js.web.internal.hashed.files;

import jakarta.servlet.http.HttpServletRequest;

/**
 * @author Allen Ziegenfus
 */
public interface ClientExtensionFilesRegistry {

	/**
	 * Get the hash of a client extension file, if it matches the client
	 * extension's immutable file pattern.
	 *
	 * @return the hash or null if the file is not immutable
	 */
	public String getHash(
		HttpServletRequest httpServletRequest, String fileURI);

	public boolean isClientExtensionFileURI(String fileURI);

}