/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {ObjectDefinitionAPI} from '@liferay/object-admin-rest-client-js/v1_0';
import {expect, mergeTests} from '@playwright/test';

import {dataApiHelpersTest} from '../../../../../fixtures/dataApiHelpersTest';
import {dataSetManagerApiHelpersTest} from '../../../../../fixtures/dataSetManagerApiHelpersTest';
import {featureFlagsTest} from '../../../../../fixtures/featureFlagsTest';
import {isolatedLayoutTest} from '../../../../../fixtures/isolatedLayoutTest';
import {loginTest} from '../../../../../fixtures/loginTest';
import {liferayConfig} from '../../../../../liferay.config';
import getDataSetResourceURL from '../../../../../utils/getDataSetResourceURL';
import getRandomString from '../../../../../utils/getRandomString';
import {dataSetFragmentPageTest} from '../../../../frontend-data-set-fragment-web/main/fixtures/dataSetFragmentPageTest';

export const test = mergeTests(
	dataApiHelpersTest,
	dataSetManagerApiHelpersTest,
	featureFlagsTest({
		'LPS-178052': {enabled: true},
	}),
	isolatedLayoutTest({publish: false}),
	loginTest(),
	dataSetFragmentPageTest
);

const KANBAN_VISUALIZATION_MODE_NAME =
	'LXC:liferay-sample-fds-visualization-mode-2';

let dataSetERC: string;
let dataSetLabel: string;

function getTextField(name: string) {
	return {
		DBType: 'String',
		businessType: 'Text',
		indexed: true,
		indexedAsKeyword: true,
		label: {en_US: name},
		name,
		required: false,
	} as const;
}

test.beforeEach(async ({apiHelpers, dataSetManagerApiHelpers}) => {
	const suffix = getRandomString()
		.replace(/[^a-z]/g, '')
		.slice(0, 8);

	const objectDefinitionName = `KanbanTask${suffix}`;

	let restApplication: string;

	await test.step('Create an object with a stage field', async () => {
		const objectDefinitionAPIClient =
			await apiHelpers.buildRestClient(ObjectDefinitionAPI);

		const {body: objectDefinition} =
			await objectDefinitionAPIClient.postObjectDefinition({
				active: true,
				label: {en_US: objectDefinitionName},
				name: objectDefinitionName,
				objectFields: [
					getTextField('description'),
					getTextField('stage'),
					getTextField('title'),
				],
				pluralLabel: {en_US: `${objectDefinitionName}s`},
				portlet: true,
				scope: 'company',
				status: {code: 0},
			});

		apiHelpers.data.push({
			id: objectDefinition.id,
			type: 'objectDefinition',
		});

		restApplication = objectDefinition.restContextPath.replace(/^\/o/, '');
	});

	await test.step('Add an entry for each stage', async () => {
		for (const [title, stage] of [
			['Task A', 'toDo'],
			['Task B', 'done'],
			['Task C', 'blocked'],
			['Task D', 'archived'],
		]) {
			await apiHelpers.objectEntry.postObjectEntry(
				{description: `Description of ${title}`, stage, title},
				restApplication.slice(1)
			);
		}
	});

	dataSetERC = getRandomString();
	dataSetLabel = getRandomString();

	await test.step('Create a data set shown on the Kanban board', async () => {
		await dataSetManagerApiHelpers.createDataSet({
			defaultVisualizationMode: KANBAN_VISUALIZATION_MODE_NAME,
			erc: dataSetERC,
			label: dataSetLabel,
			restApplication,
			restEndpoint: '/',
			restSchema: objectDefinitionName,
		});

		await dataSetManagerApiHelpers.createDataSetItemAction({
			dataSetERC,
			label_i18n: {en_US: 'Open Task'},
			url: `${liferayConfig.environment.baseUrl}/?kanbanTask={id}`,
		});

		await dataSetManagerApiHelpers.patch(
			getDataSetResourceURL({dataSetERC}),
			{
				visualizationModes: JSON.stringify([
					{
						configuration: {
							columns: [
								{label: 'To Do', value: 'toDo'},
								{label: 'In Progress', value: 'inProgress'},
								{label: 'Blocked', value: 'blocked'},
								{label: 'Done', value: 'done'},
							],
							sectionFields: {
								description: 'description',
								status: 'stage',
								title: 'title',
							},
						},
						enabled: true,
						name: KANBAN_VISUALIZATION_MODE_NAME,
					},
				]),
			}
		);
	});
});

test.afterEach(async ({dataSetManagerApiHelpers}) => {
	await dataSetManagerApiHelpers.deleteDataSet({erc: dataSetERC});
});

test(
	'Kanban visualization mode groups the items by status and moves them between columns',
	{tag: '@LPD-103639'},
	async ({dataSetFragmentPage, layout, page}) => {
		await dataSetFragmentPage.configureDataSetFragment({
			dataSetLabel,
			layout,
		});

		const blockedList = page.getByRole('list', {
			exact: true,
			name: 'Blocked',
		});
		const doneList = page.getByRole('list', {exact: true, name: 'Done'});
		const inProgressList = page.getByRole('list', {
			exact: true,
			name: 'In Progress',
		});
		const toDoList = page.getByRole('list', {exact: true, name: 'To Do'});

		await test.step('Group the items in the configured columns', async () => {
			await expect(toDoList).toContainText('Task A');
			await expect(toDoList).toContainText('Description of Task A');
			await expect(inProgressList).not.toContainText('Task');
			await expect(blockedList).toContainText('Task C');
			await expect(doneList).toContainText('Task B');
		});

		await test.step('Show the example items next to the items of the data set', async () => {
			await expect(
				toDoList
					.getByRole('listitem')
					.filter({hasText: 'Plan the sprint review'})
			).toContainText('Example');
		});

		await test.step('Name the field and the values expected when a status does not match any column', async () => {
			await expect(
				page.getByRole('alert').filter({hasText: 'archived'})
			).toContainText(
				'"stage" field has values that do not match any column: archived. Expected one of: toDo, inProgress, blocked, done.'
			);
		});

		await test.step('Move an item with its menu', async () => {
			await page
				.getByRole('button', {name: 'Actions for Task A'})
				.click();

			await page
				.getByRole('menuitem', {name: 'Move to In Progress'})
				.click();

			await expect(inProgressList).toContainText('Task A');
			await expect(toDoList).not.toContainText('Task A');
		});

		await test.step('Move an item by dragging it to another column', async () => {
			await doneList.scrollIntoViewIfNeeded();

			await inProgressList
				.getByRole('listitem')
				.filter({hasText: 'Task A'})
				.dragTo(doneList, {targetPosition: {x: 10, y: 10}});

			await expect(doneList).toContainText('Task A');
			await expect(inProgressList).not.toContainText('Task A');
		});

		await test.step('Run an item action of the data set from the menu', async () => {
			await page
				.getByRole('button', {name: 'Actions for Task B'})
				.click();

			await page.getByRole('menuitem', {name: 'Open Task'}).click();

			await expect(page).toHaveURL(/kanbanTask=\d+/);
		});
	}
);
