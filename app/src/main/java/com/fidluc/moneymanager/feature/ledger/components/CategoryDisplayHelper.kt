package com.fidluc.moneymanager.feature.ledger.components

import com.fidluc.moneymanager.data.database.entity.AccountEntity

/**
 * UI display model for hierarchical category picker lists.
 */
data class CategoryDisplayItem(
    val account: AccountEntity,
    val displayName: String,
    val isHeader: Boolean
)

/**
 * Builds a visual hierarchy list of parent categories and their indented child subcategories.
 */
fun buildCategoryDisplayItems(categories: List<AccountEntity>): List<CategoryDisplayItem> {
    val parents = categories.filter { it.parentId == null }
    val result = mutableListOf<CategoryDisplayItem>()
    val processedChildIds = mutableSetOf<Long>()

    for (parent in parents) {
        val children = categories.filter { it.parentId == parent.id }
        if (children.isEmpty()) {
            result.add(
                CategoryDisplayItem(
                    account = parent,
                    displayName = parent.name,
                    isHeader = false
                )
            )
        } else {
            result.add(
                CategoryDisplayItem(
                    account = parent,
                    displayName = parent.name,
                    isHeader = true
                )
            )
            for (child in children) {
                processedChildIds.add(child.id)
                result.add(
                    CategoryDisplayItem(
                        account = child,
                        displayName = "    ${child.name}",
                        isHeader = false
                    )
                )
            }
        }
    }

    val orphans = categories.filter { it.parentId != null && it.id !in processedChildIds }
    for (orphan in orphans) {
        result.add(
            CategoryDisplayItem(
                account = orphan,
                displayName = orphan.name,
                isHeader = false
            )
        )
    }

    return result
}

