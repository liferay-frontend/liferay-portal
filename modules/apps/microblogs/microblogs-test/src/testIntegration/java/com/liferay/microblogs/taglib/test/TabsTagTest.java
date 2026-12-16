/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.microblogs.taglib.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.service.CompanyLocalService;
import com.liferay.portal.kernel.servlet.HttpMethods;
import com.liferay.portal.kernel.servlet.ServletContextPool;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.HtmlUtil;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.portal.kernel.util.WebKeys;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.taglib.ui.TabsTag;

import jakarta.servlet.jsp.JspWriter;

import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockPageContext;

/**
 * @author Brian Wulbern
 */
@RunWith(Arquillian.class)
public class TabsTagTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new LiferayIntegrationTestRule();

	@Test
	public void testDoStartTag() throws Exception {
		ThemeDisplay themeDisplay = new ThemeDisplay();

		themeDisplay.setCompany(
			_companyLocalService.getCompany(TestPropsValues.getCompanyId()));
		themeDisplay.setLanguageId(LocaleUtil.toLanguageId(LocaleUtil.US));
		themeDisplay.setLocale(LocaleUtil.US);
		themeDisplay.setScopeGroupId(TestPropsValues.getGroupId());
		themeDisplay.setSiteGroupId(TestPropsValues.getGroupId());
		themeDisplay.setUser(TestPropsValues.getUser());

		MockHttpServletRequest mockHttpServletRequest =
			new MockHttpServletRequest(
				ServletContextPool.get(StringPool.BLANK));

		mockHttpServletRequest.setAttribute(
			WebKeys.CURRENT_URL, StringPool.SLASH);
		mockHttpServletRequest.setAttribute(
			WebKeys.THEME_DISPLAY, themeDisplay);
		mockHttpServletRequest.setMethod(HttpMethods.GET);

		TabsTag tabsTag = new TabsTag();

		String names = "&lt;" + RandomTestUtil.randomString() + "&gt;";

		tabsTag.setNames(names);

		MockHttpServletResponse mockHttpServletResponse =
			new MockHttpServletResponse();

		MockPageContext mockPageContext = new MockPageContext(
			ServletContextPool.get(StringPool.BLANK), mockHttpServletRequest,
			mockHttpServletResponse);

		tabsTag.setPageContext(mockPageContext);

		tabsTag.doStartTag();

		JspWriter jspWriter = mockPageContext.getOut();

		jspWriter.flush();

		String content = mockHttpServletResponse.getContentAsString();

		Assert.assertTrue(
			content.contains(
				"data-tab-name=\"" + HtmlUtil.escapeAttribute(names) + "\""));
	}

	@Inject
	private CompanyLocalService _companyLocalService;

}