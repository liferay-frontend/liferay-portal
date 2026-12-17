/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.frontend.js.web.internal.hashed.files;

import com.liferay.frontend.js.web.internal.configuration.FrontendCachingConfiguration;
import com.liferay.frontend.js.web.internal.util.FrontendJSWebUtil;
import com.liferay.osgi.service.tracker.collections.map.ServiceReferenceMapperFactory;
import com.liferay.osgi.service.tracker.collections.map.ServiceTrackerMap;
import com.liferay.osgi.service.tracker.collections.map.ServiceTrackerMapFactory;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.configuration.module.configuration.ConfigurationProvider;
import com.liferay.portal.kernel.frontend.hashed.files.HashedFilesUtil;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.Validator;

import jakarta.servlet.ServletContext;
import jakarta.servlet.http.HttpServletRequest;

import java.io.IOException;

import java.net.URL;
import java.net.URLConnection;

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
			bundleContext, ServletContext.class, null,
			ServiceReferenceMapperFactory.createFromFunction(
				bundleContext, ServletContext::getContextPath),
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

		return _getLastModifiedHash(dataBag._servletContext, path);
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

		private final String _immutableFilePattern;
		private final ServletContext _servletContext;

	}

	private String _getLastModifiedHash(
		ServletContext servletContext, String path) {

		try {
			URL url = servletContext.getResource(StringPool.SLASH + path);

			if (url == null) {
				return null;
			}

			URLConnection urlConnection = url.openConnection();

			long lastModified = urlConnection.getLastModified();

			if (lastModified == 0) {
				return null;
			}

			return Long.toHexString(lastModified);
		}
		catch (IOException ioException) {
			if (_log.isDebugEnabled()) {
				_log.debug(
					"Unable to get the last modified time of " + path,
					ioException);
			}

			return null;
		}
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

}