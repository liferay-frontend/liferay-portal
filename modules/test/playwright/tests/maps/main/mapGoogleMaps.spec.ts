/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {expect, mergeTests} from '@playwright/test';

import {apiHelpersTest} from '../../../fixtures/apiHelpersTest';
import {assetPublisherPagesTest} from '../../../fixtures/assetPublisherPagesTest';
import {featureFlagsTest} from '../../../fixtures/featureFlagsTest';
import {isolatedSiteTest} from '../../../fixtures/isolatedSiteTest';
import {loginTest} from '../../../fixtures/loginTest';
import {pageEditorPagesTest} from '../../../fixtures/pageEditorPagesTest';
import {liferayConfig} from '../../../liferay.config';
import {SiteSettingsPage} from '../../../pages/site-admin-web/SiteSettingsPage';
import getRandomString from '../../../utils/getRandomString';
import getDataStructureDefinition from '../../journal-web/main/utils/getDataStructureDefinition';
import getPageDefinition from '../../layout-content-page-editor-web/main/utils/getPageDefinition';
import getWidgetDefinition from '../../layout-content-page-editor-web/main/utils/getWidgetDefinition';

const test = mergeTests(
	apiHelpersTest,
	assetPublisherPagesTest,
	featureFlagsTest({
		'LPS-178052': {enabled: true},
	}),
	isolatedSiteTest,
	loginTest(),
	pageEditorPagesTest
);

test(
	'A Google Maps page loads without dialogs when the API key contains a quote',
	{
		tag: '@LPD-119562',
	},
	async ({
		apiHelpers,
		assetPublisherPage,
		browser,
		page,
		pageEditorPage,
		site,
	}) => {
		const siteSettingsPage = new SiteSettingsPage(page);

		await siteSettingsPage.goToSiteSetting(
			'Maps',
			'Maps',
			site.friendlyUrlPath
		);

		await page.getByLabel('Google Maps', {exact: true}).check();

		await page.getByLabel('Google Maps API Key').fill("key';alert(1);//");

		await siteSettingsPage.saveConfiguration();

		const structure = await apiHelpers.dataEngine.createStructure(
			site.id,
			getDataStructureDefinition({
				defaultLanguageId: 'en_US',
				fields: [{fieldType: 'geolocation', name: 'geolocation'}],
				name: getRandomString(),
			})
		);

		await apiHelpers.headlessDelivery.postStructuredContent({
			contentFields: [
				{
					contentFieldValue: {
						geo: {latitude: 47.4979, longitude: 19.0402},
					},
					name: 'geolocation',
				},
			],
			contentStructureId: Number(structure.id),
			datePublished: '2024-01-01T00:00:00Z',
			siteId: site.id,
			title: getRandomString(),
			viewableBy: 'Anyone',
		});

		const widgetId = getRandomString();

		const sitePage = await apiHelpers.headlessDelivery.createSitePage({
			pageDefinition: getPageDefinition([
				getWidgetDefinition({
					id: widgetId,
					widgetName:
						'com_liferay_asset_publisher_web_portlet_AssetPublisherPortlet',
				}),
			]),
			siteId: site.id,
			title: getRandomString(),
		});

		await pageEditorPage.goto(sitePage, site.friendlyUrlPath);

		await pageEditorPage.goToWidgetConfiguration(widgetId);

		await assetPublisherPage.openAssetSelectionTab();

		await assetPublisherPage.selectCollectionProvider('Recent Content');

		await assetPublisherPage.openDisplaySettingsTab();

		await assetPublisherPage.selectDisplayTemplate('Map');

		await assetPublisherPage.saveConfiguration();

		await assetPublisherPage.closeConfiguration();

		await pageEditorPage.publishPage();

		const guestContext = await browser.newContext({
			baseURL: liferayConfig.environment.baseUrl,
			storageState: undefined,
		});

		try {
			const guestPage = await guestContext.newPage();

			let dialogMessage: string | null = null;

			guestPage.on('dialog', async (dialog) => {
				dialogMessage = dialog.message();

				await dialog.dismiss();
			});

			await guestPage.goto(
				`/web${site.friendlyUrlPath}${sitePage.friendlyUrlPath}`
			);

			await expect(guestPage.locator('.lfr-map')).toBeVisible();

			expect(await guestPage.content()).toContain(
				'maps.googleapis.com/maps/api/js'
			);

			expect(dialogMessage).toBeNull();
		}
		finally {
			await guestContext.close();
		}
	}
);
