/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {IBaseFilterState, IBulkActionItem, IFDSState} from '../types';

const filterBulkActions = ({
	allItemsSelectedActive,
	bulkActions,
	excludedItemsValue = [],
	globalFDSState,
	onBulkActionItemClick,
	selectedItems,
}: {
	allItemsSelectedActive: boolean;
	bulkActions: Array<IBulkActionItem>;
	excludedItemsValue?: Array<any>;
	globalFDSState: IFDSState;
	onBulkActionItemClick?: Function;
	selectedItems: Array<any>;
}): Array<IBulkActionItem> => {
	if (!bulkActions) {
		return [];
	}

	const bulkActionCallbackContext = {
		activeFilters: globalFDSState?.filters.filter(
			(filter: IBaseFilterState) => filter?.active
		),
		activeSearch: globalFDSState.search,
		allItemsSelectedActive,
		selectedItems,
	};

	// Only onBulkActionItemClick receives the excluded items, so a bulk action
	// that runs another way would act on every item. Posting the excluded
	// items with the form is another option.

	const hasExcludedItems =
		allItemsSelectedActive && !!excludedItemsValue.length;

	return bulkActions
		.filter(
			(bulkAction) =>
				!bulkAction.isVisible ||
				bulkAction.isVisible(bulkActionCallbackContext)
		)
		.filter(
			(bulkAction) =>
				!hasExcludedItems ||
				(!!onBulkActionItemClick && bulkAction.target !== 'sidePanel')
		)
		.map((bulkAction) => {
			if (!bulkAction.isDisabled) {
				return bulkAction;
			}

			return {
				...bulkAction,
				data: {
					...bulkAction.data,
					disabled: bulkAction.isDisabled(bulkActionCallbackContext),
				},
			};
		});
};

export default filterBulkActions;
