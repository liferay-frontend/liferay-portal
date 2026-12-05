/**
 * SPDX-FileCopyrightText: (c) 2024 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.frontend.taglib.clay.sample.web.internal.portlet.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.frontend.taglib.clay.servlet.taglib.VerticalCardTag;
import com.liferay.layout.test.util.LayoutTestUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.Layout;
import com.liferay.portal.kernel.portlet.PortletURLFactory;
import com.liferay.portal.kernel.portlet.url.builder.PortletURLBuilder;
import com.liferay.portal.kernel.service.ServiceContextThreadLocal;
import com.liferay.portal.kernel.test.TestInfo;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.rule.DeleteAfterTestRun;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.HtmlParserUtil;
import com.liferay.portal.kernel.util.HtmlUtil;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.WebKeys;
import com.liferay.portal.osgi.web.portlet.container.test.util.PortletContainerTestUtil;
import com.liferay.portal.test.log.LogCapture;
import com.liferay.portal.test.log.LogEntry;
import com.liferay.portal.test.log.LoggerTestUtil;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.test.rule.PermissionCheckerMethodTestRule;

import jakarta.portlet.PortletRequest;

import jakarta.servlet.jsp.JspWriter;

import java.util.List;

import org.junit.Assert;
import org.junit.Before;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockPageContext;
import org.springframework.mock.web.MockServletContext;

/**
 * @author Fortunato Maldonado
 */
@RunWith(Arquillian.class)
public class ClaySamplePortletTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new AggregateTestRule(
			new LiferayIntegrationTestRule(),
			PermissionCheckerMethodTestRule.INSTANCE);

	@Before
	public void setUp() throws Exception {
		_group = GroupTestUtil.addGroup();

		ServiceContextThreadLocal.pushServiceContext(
			ServiceContextTestUtil.getServiceContext(_group.getGroupId()));
	}

	@Test
	public void testCheckboxIsDisabled() throws Exception {
		ServiceContextThreadLocal.pushServiceContext(
			ServiceContextTestUtil.getServiceContext(_group.getGroupId()));

		Layout layout = LayoutTestUtil.addTypePortletLayout(_group);

		LayoutTestUtil.addPortletToLayout(
			TestPropsValues.getUserId(), layout, _PORTLET_NAME, "column-1",
			null);

		PortletContainerTestUtil.Response response =
			PortletContainerTestUtil.request(
				PortletURLBuilder.create(
					_portletURLFactory.create(
						PortletContainerTestUtil.getHttpServletRequest(
							_group, layout),
						_PORTLET_NAME, layout.getPlid(),
						PortletRequest.RENDER_PHASE)
				).buildString());

		String body = response.getBody();

		Assert.assertTrue(
			body.contains(
				"<li class=\"nav-item\"><div class=\"custom-control " +
					"custom-checkbox\"><label><input disabled"));
	}

	@Test
	@TestInfo("LPD-118228")
	public void testDoStartTag() throws Exception {
		MockHttpServletRequest mockHttpServletRequest =
			new MockHttpServletRequest();
		MockHttpServletResponse mockHttpServletResponse =
			new MockHttpServletResponse();

		MockPageContext mockPageContext = new MockPageContext(
			new MockServletContext(), mockHttpServletRequest,
			mockHttpServletResponse);

		ThemeDisplay themeDisplay = new ThemeDisplay();

		themeDisplay.setScopeGroupId(_group.getGroupId());
		themeDisplay.setUser(TestPropsValues.getUser());

		mockHttpServletRequest.setAttribute(
			WebKeys.THEME_DISPLAY, themeDisplay);

		String imageAlt = RandomTestUtil.randomString() + "<>\"'&";
		String imageSrc = StringBundler.concat(
			"/image/journal/article?img_id=", RandomTestUtil.randomString(),
			"&t=", RandomTestUtil.randomString(), "<>\"'");

		VerticalCardTag verticalCardTag = new VerticalCardTag();

		verticalCardTag.setImageAlt(imageAlt);
		verticalCardTag.setImageSrc(imageSrc);
		verticalCardTag.setPageContext(mockPageContext);
		verticalCardTag.setTitle(RandomTestUtil.randomString());

		verticalCardTag.doStartTag();

		JspWriter jspWriter = mockPageContext.getOut();

		jspWriter.flush();

		String content = mockHttpServletResponse.getContentAsString();

		Assert.assertTrue(
			content.contains(
				" alt=\"" + HtmlUtil.escapeAttribute(imageAlt) + "\""));
		Assert.assertTrue(
			content.contains(
				" src=\"" + HtmlUtil.escapeAttribute(imageSrc) + "\""));
		Assert.assertFalse(content.contains("&amp;amp;"));
		Assert.assertTrue(content.contains("&amp;t="));
		Assert.assertFalse(content.contains(imageAlt));
		Assert.assertFalse(content.contains(imageSrc));
	}

	@Test
	public void testPublishLayoutWithClaySamplePortlet() throws Exception {
		ServiceContextThreadLocal.pushServiceContext(
			ServiceContextTestUtil.getServiceContext(_group.getGroupId()));

		Layout layout = LayoutTestUtil.addTypePortletLayout(_group);

		LayoutTestUtil.addPortletToLayout(
			TestPropsValues.getUserId(), layout, _PORTLET_NAME, "column-1",
			null);

		try (LogCapture logCapture = LoggerTestUtil.configureLog4JLogger(
				"net.htmlparser.jericho", LoggerTestUtil.ERROR)) {

			PortletContainerTestUtil.Response response =
				PortletContainerTestUtil.request(
					PortletURLBuilder.create(
						_portletURLFactory.create(
							PortletContainerTestUtil.getHttpServletRequest(
								_group, layout),
							_PORTLET_NAME, layout.getPlid(),
							PortletRequest.RENDER_PHASE)
					).buildString());

			HtmlParserUtil.extractText(response.getBody());

			List<LogEntry> logEntries = logCapture.getLogEntries();

			Assert.assertTrue(logEntries.isEmpty());
		}
	}

	@Test
	public void testSearchBarIsDisabled() throws Exception {
		ServiceContextThreadLocal.pushServiceContext(
			ServiceContextTestUtil.getServiceContext(_group.getGroupId()));

		Layout layout = LayoutTestUtil.addTypePortletLayout(_group);

		LayoutTestUtil.addPortletToLayout(
			TestPropsValues.getUserId(), layout, _PORTLET_NAME, "column-1",
			null);

		PortletContainerTestUtil.Response response =
			PortletContainerTestUtil.request(
				PortletURLBuilder.create(
					_portletURLFactory.create(
						PortletContainerTestUtil.getHttpServletRequest(
							_group, layout),
						_PORTLET_NAME, layout.getPlid(),
						PortletRequest.RENDER_PHASE)
				).buildString());

		String body = response.getBody();

		Assert.assertTrue(
			body.contains(
				"<input class=\"form-control form-control input-group-inset " +
					"input-group-inset-after\" disabled"));
	}

	private static final String _PORTLET_NAME =
		"com_liferay_clay_sample_web_portlet_ClaySamplePortlet";

	@DeleteAfterTestRun
	private Group _group;

	@Inject
	private Portal _portal;

	@Inject
	private PortletURLFactory _portletURLFactory;

}