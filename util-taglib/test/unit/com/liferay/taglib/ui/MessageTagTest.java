/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.taglib.ui;

import com.liferay.portal.kernel.language.LanguageUtil;
import com.liferay.portal.kernel.test.TestInfo;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.util.HtmlUtil;
import com.liferay.portal.test.rule.LiferayUnitTestRule;
import com.liferay.taglib.util.TagResourceBundleUtil;

import jakarta.servlet.jsp.PageContext;

import java.util.Date;
import java.util.ResourceBundle;

import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;

import org.mockito.MockedStatic;
import org.mockito.Mockito;

import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockPageContext;

/**
 * @author Brian Wulbern
 */
public class MessageTagTest {

	@ClassRule
	@Rule
	public static final LiferayUnitTestRule liferayUnitTestRule =
		LiferayUnitTestRule.INSTANCE;

	@Test
	@TestInfo("LPD-122561")
	public void testDoEndTag() throws Exception {
		String argument = "<b>" + RandomTestUtil.randomString() + "</b>";

		Object[] arguments = {argument};

		_testDoEndTag(arguments, false, argument);
		_testDoEndTag(arguments, true, HtmlUtil.escape(argument));

		Assert.assertEquals(argument, arguments[0]);

		Date date = new Date();

		_testDoEndTag(new Object[] {date}, true, date);

		int number = RandomTestUtil.randomInt();

		_testDoEndTag(new Object[] {number}, true, number);
	}

	private void _testDoEndTag(
			Object[] arguments, boolean escapeArguments,
			Object expectedArgument)
		throws Exception {

		MessageTag messageTag = new MessageTag();

		messageTag.setArguments(arguments);
		messageTag.setEscapeArguments(escapeArguments);
		messageTag.setKey(RandomTestUtil.randomString());

		MockHttpServletResponse mockHttpServletResponse =
			new MockHttpServletResponse();

		PageContext pageContext = new MockPageContext(
			null, new MockHttpServletRequest(), mockHttpServletResponse);

		messageTag.setPageContext(pageContext);

		try (MockedStatic<LanguageUtil> languageUtilMockedStatic =
				Mockito.mockStatic(LanguageUtil.class);
			MockedStatic<TagResourceBundleUtil>
				tagResourceBundleUtilMockedStatic = Mockito.mockStatic(
					TagResourceBundleUtil.class)) {

			ResourceBundle resourceBundle = Mockito.mock(ResourceBundle.class);

			languageUtilMockedStatic.when(
				() -> LanguageUtil.format(
					Mockito.eq(resourceBundle), Mockito.anyString(),
					Mockito.any(Object[].class), Mockito.eq(true))
			).thenAnswer(
				invocationOnMock -> {
					Object[] formatArguments = invocationOnMock.getArgument(2);

					Assert.assertEquals(expectedArgument, formatArguments[0]);

					return String.valueOf(formatArguments[0]);
				}
			);

			tagResourceBundleUtilMockedStatic.when(
				() -> TagResourceBundleUtil.getResourceBundle(pageContext)
			).thenReturn(
				resourceBundle
			);

			messageTag.doEndTag();
		}

		Assert.assertEquals(
			String.valueOf(expectedArgument),
			mockHttpServletResponse.getContentAsString());
	}

}