/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import css from './styles/index.css';

import type {
	FDSVisualizationMode,
	FDSVisualizationModeArgs,
	FDSVisualizationModeItem,
	FDSVisualizationModeItemAction,
} from '@liferay/js-api/data-set';

interface IColumn {
	label: string;
	value: string;
}

interface IDraggedCard {
	column: IColumn;
	item: FDSVisualizationModeItem;
}

const DEFAULT_COLUMNS: IColumn[] = [
	{label: 'To Do', value: 'toDo'},
	{label: 'In Progress', value: 'inProgress'},
	{label: 'Done', value: 'done'},
];

const EXAMPLE_ITEMS = [
	{
		assignee: {name: 'Alex Kim'},
		description:
			'Collect the demos of every team and book a room for the review.',
		dueInDays: 2,
		priority: 'high',
		status: 'toDo',
		title: 'Plan the sprint review',
	},
	{
		assignee: {name: 'Sam Lee'},
		description: 'Add the new steps for setting up a local environment.',
		dueInDays: 7,
		priority: 'medium',
		status: 'inProgress',
		title: 'Update the onboarding guide',
	},
	{
		assignee: {name: 'Jordan Diaz'},
		description: 'Several links in the footer point to removed pages.',
		dueInDays: -3,
		priority: 'low',
		status: 'inProgress',
		title: 'Fix the broken links in the footer',
	},
	{
		assignee: {name: 'Alex Kim'},
		description: 'Share the highlights of the release with the customers.',
		priority: 'medium',
		status: 'done',
		title: 'Publish the release notes',
	},
];

const PRIORITY_DISPLAY_TYPES: Record<string, string> = {
	high: 'danger',
	low: 'info',
	medium: 'warning',
};

const STYLE_ELEMENT_ID = 'liferay-sample-fds-kanban-style';

const SVG_NAMESPACE = 'http://www.w3.org/2000/svg';

function addStyle() {
	if (document.getElementById(STYLE_ELEMENT_ID)) {
		return;
	}

	const style = document.createElement('style');

	style.id = STYLE_ELEMENT_ID;
	style.textContent = css;

	document.head.append(style);
}

function isRecord(value: unknown): value is Record<string, unknown> {
	return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function getText(value: unknown): string {
	if (
		typeof value === 'boolean' ||
		typeof value === 'number' ||
		typeof value === 'string'
	) {
		return String(value);
	}

	if (isRecord(value)) {
		return getText(value.name ?? value.label ?? value.key);
	}

	return '';
}

function getKey(value: unknown): string {
	if (isRecord(value)) {
		return getText(value.key ?? value.code ?? value.name);
	}

	return getText(value);
}

function createExampleItems(): FDSVisualizationModeItem[] {
	return EXAMPLE_ITEMS.map(({dueInDays, ...exampleItem}) => {
		if (dueInDays === undefined) {
			return exampleItem;
		}

		const dueDate = new Date();

		dueDate.setUTCDate(dueDate.getUTCDate() + dueInDays);

		return {...exampleItem, dueDate: dueDate.toISOString().slice(0, 10)};
	});
}

function getStatusValue(currentValue: unknown, column: IColumn) {
	if (typeof currentValue === 'boolean') {
		return column.value === 'true';
	}

	if (isRecord(currentValue)) {
		return {key: column.value};
	}

	return column.value;
}

function getColumns(config: FDSVisualizationModeArgs['config']): IColumn[] {
	const columns = Array.isArray(config?.columns)
		? config.columns.flatMap((column: unknown) => {
				if (typeof column === 'string' && column) {
					return [{label: column, value: column}];
				}

				if (
					isRecord(column) &&
					typeof column.value === 'string' &&
					column.value
				) {
					return [
						{
							label:
								typeof column.label === 'string' && column.label
									? column.label
									: column.value,
							value: column.value,
						},
					];
				}

				return [];
			})
		: [];

	return columns.length ? columns : DEFAULT_COLUMNS;
}

function getColumn(columns: IColumn[], value: unknown) {
	const key = getKey(value).toLowerCase();
	const text = getText(value).toLowerCase();

	return columns.find(
		(column) =>
			column.value.toLowerCase() === key ||
			column.label.toLowerCase() === text
	);
}

function getInitials(name: string) {
	return name
		.split(/\s+/)
		.filter(Boolean)
		.slice(0, 2)
		.map((word) => word[0].toUpperCase())
		.join('');
}

function createIcon(symbol: string) {
	const svg = document.createElementNS(SVG_NAMESPACE, 'svg');

	svg.setAttribute('aria-hidden', 'true');
	svg.setAttribute('class', `lexicon-icon lexicon-icon-${symbol}`);

	const use = document.createElementNS(SVG_NAMESPACE, 'use');

	use.setAttribute('href', `${Liferay.Icons.spritemap}#${symbol}`);

	svg.append(use);

	return svg;
}

function createAssignee(value: unknown) {
	const name = getText(value);

	if (!name) {
		return null;
	}

	const assignee = document.createElement('span');

	assignee.className = 'align-items-center d-inline-flex';

	const sticker = document.createElement('span');

	sticker.ariaHidden = 'true';
	sticker.className =
		'mr-1 sticker sticker-circle sticker-secondary sticker-sm';

	const imageURL = isRecord(value) ? value.image : undefined;

	if (typeof imageURL === 'string' && imageURL) {
		const overlay = document.createElement('span');

		overlay.className = 'sticker-overlay';

		const image = document.createElement('img');

		image.alt = '';
		image.className = 'sticker-img';
		image.src = imageURL;

		overlay.append(image);

		sticker.append(overlay);
	}
	else {
		sticker.textContent = getInitials(name);
	}

	assignee.append(sticker, name);

	return assignee;
}

function createDueDate(dateTimeFormat: Intl.DateTimeFormat, value: unknown) {
	if (typeof value !== 'number' && typeof value !== 'string') {
		return null;
	}

	const date = new Date(value);

	if (Number.isNaN(date.getTime())) {
		return null;
	}

	const today = new Date();

	today.setUTCHours(0, 0, 0, 0);

	const overdue = date < today;

	const time = document.createElement('time');

	time.className = overdue ? 'font-weight-semi-bold text-danger' : '';
	time.dateTime = date.toISOString();
	time.textContent = `${overdue ? 'Overdue' : 'Due'} ${dateTimeFormat.format(date)}`;

	return time;
}

function createPriority(value: unknown) {
	const text = getText(value);

	if (!text) {
		return null;
	}

	const priority = document.createElement('span');

	priority.className = `label label-${
		PRIORITY_DISPLAY_TYPES[getKey(value).toLowerCase()] ?? 'secondary'
	} m-0`;

	const labelItem = document.createElement('span');

	labelItem.className = 'label-item label-item-expand';
	labelItem.textContent = text;

	priority.append(labelItem);

	return priority;
}

const fdsVisualizationMode: FDSVisualizationMode = (container, initialArgs) => {
	const dateTimeFormat = new Intl.DateTimeFormat(initialArgs.locale, {
		dateStyle: 'medium',
		timeZone: 'UTC',
	});

	addStyle();

	const warningAlert = document.createElement('div');

	warningAlert.className = 'alert alert-warning';
	warningAlert.hidden = true;
	warningAlert.setAttribute('role', 'alert');

	const board = document.createElement('div');

	board.ariaLabel = 'Kanban';
	board.className = 'liferay-sample-fds-kanban';
	board.setAttribute('role', 'group');

	container.append(warningAlert, board);

	let args = initialArgs;
	let columns = getColumns(initialArgs.config);
	let draggedCard: IDraggedCard | null = null;
	let openMenu: HTMLElement | null = null;
	let redraw = () => {};

	const exampleItems = createExampleItems();

	const isExampleItem = (item: FDSVisualizationModeItem) =>
		exampleItems.includes(item);

	const getItemValue = (item: FDSVisualizationModeItem, section: string) =>
		isExampleItem(item) ? item[section] : args.getItemValue(item, section);

	const closeMenu = () => {
		if (!openMenu) {
			return;
		}

		openMenu.classList.remove('show');

		openMenu.previousElementSibling?.setAttribute('aria-expanded', 'false');

		openMenu = null;
	};

	const handleDocumentClick = (event: MouseEvent) => {
		if (
			openMenu &&
			!openMenu.parentElement?.contains(event.target as Node)
		) {
			closeMenu();
		}
	};

	const handleDocumentKeyDown = (event: KeyboardEvent) => {
		if (event.key === 'Escape') {
			closeMenu();
		}
	};

	document.addEventListener('click', handleDocumentClick);
	document.addEventListener('keydown', handleDocumentKeyDown);

	const moveItem = async (
		item: FDSVisualizationModeItem,
		column: IColumn
	) => {
		closeMenu();

		if (isExampleItem(item)) {
			item.status = column.value;

			redraw();

			return;
		}

		const fieldName = args.schema?.status;

		if (!fieldName) {
			return;
		}

		board.ariaBusy = 'true';

		try {
			await args.updateItem(item, {
				[fieldName]: getStatusValue(item[fieldName], column),
			});
		}
		catch {
			return;
		}
		finally {
			board.ariaBusy = 'false';
		}
	};

	const createMenuItem = (
		label: string,
		onClick: () => void,
		{disabled = false, icon}: {disabled?: boolean; icon?: string} = {}
	) => {
		const menuItem = document.createElement('li');

		menuItem.setAttribute('role', 'none');

		const menuButton = document.createElement('button');

		menuButton.className = 'dropdown-item';
		menuButton.disabled = disabled;
		menuButton.type = 'button';
		menuButton.setAttribute('role', 'menuitem');

		if (icon) {
			const iconElement = createIcon(icon);

			iconElement.classList.add('mr-2');

			menuButton.append(iconElement);
		}

		menuButton.append(label);

		menuButton.addEventListener('click', () => {
			closeMenu();

			onClick();
		});

		menuItem.append(menuButton);

		return menuItem;
	};

	const createMenu = (
		item: FDSVisualizationModeItem,
		column: IColumn | null,
		title: string,
		actions: ReadonlyArray<FDSVisualizationModeItemAction>
	) => {
		const dropdown = document.createElement('div');

		dropdown.className = 'dropdown liferay-sample-fds-kanban-menu';

		const button = document.createElement('button');

		button.ariaExpanded = 'false';
		button.ariaHasPopup = 'menu';
		button.ariaLabel = `Actions for ${title}`;
		button.className = 'btn btn-monospaced btn-sm btn-unstyled';
		button.type = 'button';

		button.append(createIcon('ellipsis-v'));

		const menu = document.createElement('ul');

		menu.className = 'dropdown-menu dropdown-menu-right';
		menu.setAttribute('role', 'menu');

		if (column) {
			for (const targetColumn of columns) {
				if (targetColumn.value !== column.value) {
					menu.append(
						createMenuItem(`Move to ${targetColumn.label}`, () =>
							moveItem(item, targetColumn)
						)
					);
				}
			}
		}

		if (column && actions.length) {
			const divider = document.createElement('li');

			divider.className = 'dropdown-divider';
			divider.setAttribute('role', 'separator');

			menu.append(divider);
		}

		for (const action of actions) {
			menu.append(
				createMenuItem(action.label, action.execute, {
					disabled: action.disabled,
					icon: action.icon,
				})
			);
		}

		button.addEventListener('click', () => {
			const open = openMenu === menu;

			closeMenu();

			if (!open) {
				menu.classList.add('show');

				button.ariaExpanded = 'true';

				openMenu = menu;
			}
		});

		dropdown.append(button, menu);

		return dropdown;
	};

	const createCard = (
		item: FDSVisualizationModeItem,
		column: IColumn,
		movable: boolean
	) => {
		const card = document.createElement('li');

		card.className = 'card liferay-sample-fds-kanban-card';

		const body = document.createElement('div');

		body.className = 'card-body p-3';

		const header = document.createElement('div');

		header.className = 'align-items-start d-flex';

		const title = getText(getItemValue(item, 'title'));

		const titleElement = document.createElement('div');

		titleElement.className = 'flex-grow-1 font-weight-semi-bold';
		titleElement.textContent = title;

		header.append(titleElement);

		const example = isExampleItem(item);

		if (example) {
			const exampleLabel = document.createElement('span');

			exampleLabel.className = 'label label-secondary ml-2 mr-1';
			exampleLabel.textContent = 'Example';

			header.append(exampleLabel);
		}

		const canMove = example || (movable && args.canUpdateItem(item));

		const actions = example ? [] : args.getItemActions(item);

		if (canMove || actions.length) {
			header.append(
				createMenu(item, canMove ? column : null, title, actions)
			);
		}

		if (canMove) {
			card.draggable = true;

			card.addEventListener('dragstart', (event) => {
				closeMenu();

				draggedCard = {column, item};

				event.dataTransfer?.setData('text/plain', title);

				if (event.dataTransfer) {
					event.dataTransfer.effectAllowed = 'move';
				}

				card.classList.add('liferay-sample-fds-kanban-dragging');
			});

			card.addEventListener('dragend', () => {
				draggedCard = null;

				card.classList.remove('liferay-sample-fds-kanban-dragging');
			});
		}

		body.append(header);

		const descriptionText = getText(getItemValue(item, 'description'));

		if (descriptionText) {
			const description = document.createElement('p');

			description.className =
				'liferay-sample-fds-kanban-description mb-0 mt-1 small text-secondary';
			description.textContent = descriptionText;

			body.append(description);
		}

		const footerElements = [
			createPriority(getItemValue(item, 'priority')),
			createAssignee(getItemValue(item, 'assignee')),
			createDueDate(dateTimeFormat, getItemValue(item, 'dueDate')),
		].filter((element): element is HTMLElement => !!element);

		if (footerElements.length) {
			const footer = document.createElement('div');

			footer.className =
				'align-items-center c-gap-2 d-flex flex-wrap mt-2 small';

			footer.append(...footerElements);

			body.append(footer);
		}

		card.append(body);

		return card;
	};

	const createColumn = (
		column: IColumn,
		items: FDSVisualizationModeItem[],
		movable: boolean
	) => {
		const section = document.createElement('section');

		section.className = 'liferay-sample-fds-kanban-column';

		const header = document.createElement('div');

		header.className = 'liferay-sample-fds-kanban-column-header';

		const count = document.createElement('span');

		count.className = 'badge badge-pill badge-secondary';
		count.textContent = String(items.length);

		header.append(column.label, count);

		const list = document.createElement('ul');

		list.ariaLabel = column.label;
		list.className = 'liferay-sample-fds-kanban-cards';

		list.append(...items.map((item) => createCard(item, column, movable)));

		section.append(header, list);

		section.addEventListener('dragover', (event) => {
			if (draggedCard && draggedCard.column.value !== column.value) {
				event.preventDefault();

				section.classList.add('liferay-sample-fds-kanban-drop-target');
			}
		});

		section.addEventListener('dragleave', (event) => {
			if (!section.contains(event.relatedTarget as Node | null)) {
				section.classList.remove(
					'liferay-sample-fds-kanban-drop-target'
				);
			}
		});

		section.addEventListener('drop', (event) => {
			event.preventDefault();

			section.classList.remove('liferay-sample-fds-kanban-drop-target');

			const droppedCard = draggedCard;

			draggedCard = null;

			if (droppedCard && droppedCard.column.value !== column.value) {
				moveItem(droppedCard.item, column);
			}
		});

		return section;
	};

	const draw = (updatedArgs: FDSVisualizationModeArgs) => {
		args = updatedArgs;
		columns = getColumns(args.config);

		closeMenu();

		const statusFieldName = args.schema?.status ?? 'status';

		const columnItems = new Map<IColumn, FDSVisualizationModeItem[]>(
			columns.map((column) => [column, []])
		);
		const unmatchedValues = new Set<string>();

		for (const item of args.items) {
			const value = args.getItemValue(item, 'status');

			const column = getColumn(columns, value);

			if (column) {
				columnItems.get(column)?.push(item);
			}
			else {
				unmatchedValues.add(getText(value) || '(empty)');
			}
		}

		exampleItems.forEach((exampleItem, index) => {
			const column =
				getColumn(columns, exampleItem.status) ??
				columns[index % columns.length];

			exampleItem.status = column.value;

			columnItems.get(column)?.push(exampleItem);
		});

		warningAlert.hidden = !unmatchedValues.size;
		warningAlert.textContent = unmatchedValues.size
			? `Some items are not shown because the "${statusFieldName}" field has values that do not match any column: ${[
					...unmatchedValues,
				].join(', ')}. Expected one of: ${columns
					.map(({value}) => value)
					.join(', ')}.`
			: '';

		const movable = !statusFieldName.includes('.');

		board.replaceChildren(
			...columns.map((column) =>
				createColumn(column, columnItems.get(column) ?? [], movable)
			)
		);
	};

	redraw = () => draw(args);

	return {
		destroy: () => {
			document.removeEventListener('click', handleDocumentClick);
			document.removeEventListener('keydown', handleDocumentKeyDown);
		},
		update: draw,
	};
};

export default fdsVisualizationMode;
