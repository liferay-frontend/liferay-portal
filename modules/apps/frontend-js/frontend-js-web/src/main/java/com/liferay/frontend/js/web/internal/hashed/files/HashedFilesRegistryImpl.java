/**
 * SPDX-FileCopyrightText: (c) 2025 Liferay, Inc. https://liferay.com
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
import com.liferay.portal.kernel.frontend.hashed.files.CachingStrategy;
import com.liferay.portal.kernel.frontend.hashed.files.HashedFilesRegistry;
import com.liferay.portal.kernel.frontend.hashed.files.HashedFilesUtil;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;

import jakarta.servlet.ServletContext;
import jakarta.servlet.http.HttpServletRequest;

import java.io.IOException;

import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLConnection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Dictionary;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import org.osgi.framework.Bundle;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceReference;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Reference;
import org.osgi.util.tracker.ServiceTrackerCustomizer;

/**
 * @author Iván Zaera Avellón
 */
@Component(
	service = {ClientExtensionFilesRegistry.class, HashedFilesRegistry.class}
)
public class HashedFilesRegistryImpl
	implements ClientExtensionFilesRegistry, HashedFilesRegistry {

	public void forEachHashedFileURI(BiConsumer<String, String> biConsumer) {
		for (DataBag dataBag : _serviceTrackerMap.values()) {
			Map<String, String> hashedFileURIs = dataBag._hashedFileURIs;

			for (Map.Entry<String, String> entry : hashedFileURIs.entrySet()) {
				biConsumer.accept(entry.getKey(), entry.getValue());
			}
		}
	}

	public void forEachServletContextHash(
		BiConsumer<String, String> biConsumer) {

		for (String key : _serviceTrackerMap.keySet()) {
			DataBag dataBag = _serviceTrackerMap.getService(key);

			Map<String, String> hashedFileURIs = dataBag._hashedFileURIs;

			if (hashedFileURIs.isEmpty()) {
				continue;
			}

			biConsumer.accept(
				FrontendJSWebUtil.getServletContextNameFromServletContextPath(
					_portal, key),
				dataBag._servletContextHash);
		}
	}

	@Override
	public CachingStrategy getCachingStrategy(
		HttpServletRequest httpServletRequest) {

		FrontendCachingConfiguration frontendCachingConfiguration =
			FrontendJSWebUtil.getFrontendCachingConfiguration(
				_portal.getCompanyId(httpServletRequest),
				_configurationProvider);

		return CachingStrategy.fromValue(
			frontendCachingConfiguration.cachingStrategy(),
			CachingStrategy.DO_NOT_USE_HASHES);
	}

	@Override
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

		if ((dataBag == null) || !dataBag._clientExtension ||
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

	public String getHashedFileURI(String unhashedFileURI) {
		DataBag dataBag = _serviceTrackerMap.getService(
			FrontendJSWebUtil.getServletContextPathFromFileURI(
				unhashedFileURI, _portal));

		if (dataBag == null) {
			return null;
		}

		Map<String, String> hashedFileURIs = dataBag._hashedFileURIs;

		return hashedFileURIs.get(unhashedFileURI);
	}

	@Override
	public URL getResource(String fileURI) {
		if (!HashedFilesUtil.containsHash(fileURI)) {
			String hashedFileURI = getHashedFileURI(fileURI);

			if (hashedFileURI != null) {
				fileURI = hashedFileURI;
			}
		}

		DataBag dataBag = _serviceTrackerMap.getService(
			FrontendJSWebUtil.getServletContextPathFromFileURI(
				fileURI, _portal));

		if (dataBag == null) {
			return null;
		}

		try {
			ServletContext servletContext = dataBag._servletContext;

			return servletContext.getResource(
				FrontendJSWebUtil.getServletContextResourcePathFromFileURI(
					fileURI, _portal));
		}
		catch (MalformedURLException malformedURLException) {
			throw new RuntimeException(malformedURLException);
		}
	}

	@Override
	public String getServletContextHash(String servletContextName) {
		DataBag dataBag = _serviceTrackerMap.getService(
			FrontendJSWebUtil.getServletContextPathFromServletContextName(
				_portal, servletContextName));

		if (dataBag == null) {
			return null;
		}

		return dataBag._servletContextHash;
	}

	@Override
	public boolean isClientExtensionFileURI(String fileURI) {
		DataBag dataBag = _serviceTrackerMap.getService(
			FrontendJSWebUtil.getServletContextPathFromFileURI(
				fileURI, _portal));

		if ((dataBag == null) || !dataBag._clientExtension) {
			return false;
		}

		return true;
	}

	@Activate
	protected void activate(BundleContext bundleContext) {
		_bundleContext = bundleContext;

		_serviceTrackerMap = ServiceTrackerMapFactory.openSingleValueMap(
			_bundleContext, ServletContext.class, null,
			ServiceReferenceMapperFactory.createFromFunction(
				_bundleContext, ServletContext::getContextPath),
			new ServiceTrackerCustomizer<ServletContext, DataBag>() {

				@Override
				public DataBag addingService(
					ServiceReference<ServletContext> serviceReference) {

					ServletContext servletContext = _bundleContext.getService(
						serviceReference);

					Map<String, String> hashedFileURIs = _getHashedFileURIs(
						servletContext);

					boolean clientExtension = _isClientExtension(
						serviceReference);

					if (hashedFileURIs.isEmpty() && !clientExtension) {
						_bundleContext.ungetService(serviceReference);

						return null;
					}

					return new DataBag(
						clientExtension, hashedFileURIs,
						_getImmutableFilePattern(serviceReference),
						servletContext, _getServletContextHash(hashedFileURIs));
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

					_bundleContext.ungetService(serviceReference);
				}

			});
	}

	@Deactivate
	protected void deactivate() {
		_serviceTrackerMap.close();
	}

	protected static class DataBag {

		protected DataBag(
			boolean clientExtension, Map<String, String> hashedFileURIs,
			String immutableFilePattern, ServletContext servletContext,
			String servletContextHash) {

			_clientExtension = clientExtension;
			_hashedFileURIs = hashedFileURIs;
			_immutableFilePattern = immutableFilePattern;
			_servletContext = servletContext;
			_servletContextHash = servletContextHash;
		}

		private final boolean _clientExtension;
		private final Map<String, String> _hashedFileURIs;
		private final String _immutableFilePattern;
		private final ServletContext _servletContext;
		private final String _servletContextHash;

	}

	private Map<String, String> _getHashedFileURIs(
		ServletContext servletContext) {

		boolean theme = false;

		String contextPath = servletContext.getContextPath();

		try {
			URL url = servletContext.getResource(
				"/WEB-INF/liferay-look-and-feel.xml");

			if (url != null) {
				theme = true;
			}
		}
		catch (MalformedURLException malformedURLException) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					"Unable to check if context path " + contextPath +
						" contains a theme",
					malformedURLException);
			}
		}

		Set<String> hashedResourcePaths = new HashSet<>();

		if (theme) {
			hashedResourcePaths.addAll(
				_getHashedResourcePaths(servletContext, "/css/"));
			hashedResourcePaths.addAll(
				_getHashedResourcePaths(servletContext, "/js/"));
		}
		else {
			Set<String> hashedResourceFullPaths = _getHashedResourcePaths(
				servletContext, "/META-INF/resources/");

			for (String hashedResourceFullPath : hashedResourceFullPaths) {
				hashedResourcePaths.add(hashedResourceFullPath.substring(19));
			}
		}

		Map<String, String> hashedFileURIs = new HashMap<>();

		for (String hashedResourcePath : hashedResourcePaths) {
			hashedFileURIs.put(
				contextPath + HashedFilesUtil.removeHash(hashedResourcePath),
				contextPath + hashedResourcePath);
		}

		return hashedFileURIs;
	}

	private Set<String> _getHashedResourcePaths(
		ServletContext servletContext, String folderPath) {

		Set<String> resourcePaths = servletContext.getResourcePaths(folderPath);

		if (resourcePaths == null) {
			return Collections.emptySet();
		}

		Set<String> hashedResourcePaths = new HashSet<>();

		for (String resourcePath : resourcePaths) {
			if (resourcePath.endsWith(StringPool.SLASH)) {
				hashedResourcePaths.addAll(
					_getHashedResourcePaths(servletContext, resourcePath));
			}
			else if (HashedFilesUtil.containsHash(resourcePath)) {
				hashedResourcePaths.add(resourcePath);
			}
		}

		return hashedResourcePaths;
	}

	private String _getImmutableFilePattern(
		ServiceReference<ServletContext> serviceReference) {

		Bundle bundle = serviceReference.getBundle();

		if (bundle == null) {
			return null;
		}

		Dictionary<String, String> headers = bundle.getHeaders(
			StringPool.BLANK);

		return headers.get("Liferay-Client-Extension-Immutable-File-Pattern");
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

	private String _getServletContextHash(Map<String, String> hashedFileURIs) {
		Set<String> hashesSet = new HashSet<>();

		for (String hashedFileURI : hashedFileURIs.values()) {
			hashesSet.add(HashedFilesUtil.getHash(hashedFileURI));
		}

		List<String> hashesList = new ArrayList<>(hashesSet);

		Collections.sort(hashesList);

		String hashesString = StringUtil.merge(hashesList, StringPool.PIPE);

		return HashedFilesUtil.computeHash(hashesString);
	}

	private boolean _isClientExtension(
		ServiceReference<ServletContext> serviceReference) {

		Bundle bundle = serviceReference.getBundle();

		if (bundle == null) {
			return false;
		}

		Dictionary<String, String> headers = bundle.getHeaders(
			StringPool.BLANK);

		if (headers.get("Liferay-Client-Extension-Frontend") != null) {
			return true;
		}

		return false;
	}

	private static final Log _log = LogFactoryUtil.getLog(
		HashedFilesRegistryImpl.class);

	private BundleContext _bundleContext;

	@Reference
	private ConfigurationProvider _configurationProvider;

	private final Map<String, Pattern> _patterns = new ConcurrentHashMap<>();

	@Reference
	private Portal _portal;

	private ServiceTrackerMap<String, DataBag> _serviceTrackerMap;

}