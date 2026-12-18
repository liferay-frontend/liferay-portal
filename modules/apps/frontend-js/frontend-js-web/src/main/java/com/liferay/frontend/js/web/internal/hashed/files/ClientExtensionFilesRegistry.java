/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.frontend.js.web.internal.hashed.files;

import com.liferay.frontend.js.web.internal.configuration.FrontendCachingConfiguration;
import com.liferay.frontend.js.web.internal.util.FrontendJSWebUtil;
import com.liferay.osgi.service.tracker.collections.map.ServiceTrackerMap;
import com.liferay.osgi.service.tracker.collections.map.ServiceTrackerMapFactory;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.configuration.module.configuration.ConfigurationProvider;
import com.liferay.portal.kernel.frontend.hashed.files.HashedFilesUtil;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;

import jakarta.servlet.ServletContext;
import jakarta.servlet.http.HttpServletRequest;

import java.io.IOException;
import java.io.InputStream;

import java.net.URL;
import java.net.URLConnection;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

import java.util.Dictionary;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import org.osgi.framework.Bundle;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceReference;
import org.osgi.util.tracker.ServiceTrackerCustomizer;

/**
 * @author Allen Ziegenfus
 */
public class ClientExtensionFilesRegistry {

	public ClientExtensionFilesRegistry(
		BundleContext bundleContext,
		ConfigurationProvider configurationProvider, Portal portal) {

		_configurationProvider = configurationProvider;
		_portal = portal;

		_serviceTrackerMap = ServiceTrackerMapFactory.openSingleValueMap(
			bundleContext, ServletContext.class, "osgi.web.contextpath",
			new ServiceTrackerCustomizer<ServletContext, DataBag>() {

				@Override
				public DataBag addingService(
					ServiceReference<ServletContext> serviceReference) {

					Bundle bundle = serviceReference.getBundle();

					if (!FrontendJSWebUtil.isClientExtension(bundle)) {
						return null;
					}

					Dictionary<String, String> headers = bundle.getHeaders(
						StringPool.BLANK);

					return new DataBag(
						headers.get(
							"Liferay-Client-Extension-Immutable-File-Pattern"),
						bundleContext.getService(serviceReference));
				}

				@Override
				public void modifiedService(
					ServiceReference<ServletContext> serviceReference,
					DataBag dataBag) {
				}

				@Override
				public void removedService(
					ServiceReference<ServletContext> serviceReference,
					DataBag dataBag) {

					bundleContext.ungetService(serviceReference);
				}

			});
	}

	public void close() {
		_serviceTrackerMap.close();
	}

	public String getETag(String fileURI, URL url) {
		DataBag dataBag = _serviceTrackerMap.getService(
			FrontendJSWebUtil.getServletContextPathFromFileURI(
				fileURI, _portal));

		if ((dataBag == null) || (url == null)) {
			return null;
		}

		String contentHash = dataBag._getContentHash(url);

		if (contentHash == null) {
			return null;
		}

		return StringBundler.concat("W/\"", contentHash, StringPool.QUOTE);
	}

	public String getHash(
		HttpServletRequest httpServletRequest, String fileURI) {

		String hash = HashedFilesUtil.getHash(fileURI);

		if (hash != null) {
			return hash;
		}

		String servletContextPath =
			FrontendJSWebUtil.getServletContextPathFromFileURI(
				fileURI, _portal);

		DataBag dataBag = _serviceTrackerMap.getService(servletContextPath);

		if ((dataBag == null) ||
			(fileURI.length() <= (servletContextPath.length() + 1))) {

			return null;
		}

		String immutableFilePattern = dataBag._immutableFilePattern;

		if (immutableFilePattern == null) {
			FrontendCachingConfiguration frontendCachingConfiguration =
				FrontendJSWebUtil.getFrontendCachingConfiguration(
					_portal.getCompanyId(httpServletRequest),
					_configurationProvider);

			immutableFilePattern =
				frontendCachingConfiguration.
					clientExtensionImmutableFilePattern();
		}

		Pattern pattern = _getPattern(immutableFilePattern);

		if (pattern == null) {
			return null;
		}

		String path = fileURI.substring(servletContextPath.length() + 1);

		Matcher matcher = pattern.matcher(path);

		if (!matcher.matches()) {
			return null;
		}

		if ((matcher.groupCount() > 0) &&
			Validator.isNotNull(matcher.group(1))) {

			return matcher.group(1);
		}

		try {
			return dataBag._getContentHash(
				dataBag._servletContext.getResource(StringPool.SLASH + path));
		}
		catch (IOException ioException) {
			if (_log.isDebugEnabled()) {
				_log.debug(
					"Unable to get the content hash of " + path, ioException);
			}

			return null;
		}
	}

	public boolean isClientExtensionFileURI(String fileURI) {
		DataBag dataBag = _serviceTrackerMap.getService(
			FrontendJSWebUtil.getServletContextPathFromFileURI(
				fileURI, _portal));

		if (dataBag == null) {
			return false;
		}

		return true;
	}

	protected static class DataBag {

		protected DataBag(
			String immutableFilePattern, ServletContext servletContext) {

			_immutableFilePattern = immutableFilePattern;
			_servletContext = servletContext;
		}

		private String _getContentHash(URL url) {
			if (url == null) {
				return null;
			}

			try {
				URLConnection urlConnection = url.openConnection();

				long lastModified = urlConnection.getLastModified();

				String key = url.toString();

				ContentHash contentHash = _contentHashes.get(key);

				if ((contentHash != null) &&
					(contentHash._lastModified == lastModified)) {

					return contentHash._hash;
				}

				MessageDigest messageDigest = MessageDigest.getInstance(
					"SHA-256");

				try (InputStream inputStream = url.openStream()) {
					messageDigest.update(inputStream.readAllBytes());
				}

				String hash = StringUtil.bytesToHexString(
					messageDigest.digest());

				_contentHashes.put(key, new ContentHash(hash, lastModified));

				return hash;
			}
			catch (IOException | NoSuchAlgorithmException exception) {
				if (_log.isDebugEnabled()) {
					_log.debug(
						"Unable to get the content hash of " + url, exception);
				}

				return null;
			}
		}

		private final Map<String, ContentHash> _contentHashes =
			new ConcurrentHashMap<>();
		private final String _immutableFilePattern;
		private final ServletContext _servletContext;

	}

	private Pattern _getPattern(String regex) {
		if (Validator.isNull(regex)) {
			return null;
		}

		return _patterns.computeIfAbsent(
			regex,
			key -> {
				try {
					return Pattern.compile(key);
				}
				catch (PatternSyntaxException patternSyntaxException) {
					if (_log.isWarnEnabled()) {
						_log.warn(
							"Invalid client extension immutable file pattern " +
								key,
							patternSyntaxException);
					}

					return null;
				}
			});
	}

	private static final Log _log = LogFactoryUtil.getLog(
		ClientExtensionFilesRegistry.class);

	private final ConfigurationProvider _configurationProvider;
	private final Map<String, Pattern> _patterns = new ConcurrentHashMap<>();
	private final Portal _portal;
	private final ServiceTrackerMap<String, DataBag> _serviceTrackerMap;

	private static class ContentHash {

		private ContentHash(String hash, long lastModified) {
			_hash = hash;
			_lastModified = lastModified;
		}

		private final String _hash;
		private final long _lastModified;

	}

}