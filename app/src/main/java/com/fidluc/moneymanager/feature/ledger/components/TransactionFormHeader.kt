package com.fidluc.moneymanager.feature.ledger.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.ui.icons.Calculate
import com.fidluc.moneymanager.core.ui.icons.CalendarMonth
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.NumericInputGrouping

/**
 * Header section of Add/Edit Transaction form containing tabs, date picker, and amount input.
 */
@Composable
fun TransactionFormHeader(
    modifier: Modifier = Modifier,
    tabs: List<String>,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    selectedTimestamp: Long,
    onDatePickerClick: () -> Unit,
    amountText: String,
    onAmountChange: (String) -> Unit,
    onCalculatorClick: () -> Unit,
    currencySymbol: String,
    themeTabColor: Color,
    tabsEnabled: Boolean = true
) {
    Column(modifier = modifier.fillMaxWidth()) {
        // Tab Row (scrollable when 4+ tabs such as Friend / Personal IOU)
        val tabContent: @Composable () -> Unit = {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTabIndex == index,
                    enabled = tabsEnabled || selectedTabIndex == index,
                    onClick = { if (tabsEnabled) onTabSelected(index) },
                    text = {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (selectedTabIndex == index) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedTabIndex == index) themeTabColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }
        if (tabs.size >= 4) {
            SecondaryScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                containerColor = Color.Transparent,
                contentColor = themeTabColor,
                edgePadding = 0.dp,
                divider = {},
                modifier = Modifier.fillMaxWidth(),
                tabs = tabContent
            )
        } else {
            SecondaryTabRow(
                selectedTabIndex = selectedTabIndex,
                containerColor = Color.Transparent,
                contentColor = themeTabColor,
                divider = {},
                modifier = Modifier.fillMaxWidth(),
                tabs = tabContent
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Section Title: Transaction Details
        Text(
            text = "Transaction Details",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = themeTabColor,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Date Picker Row
        TransactionPickerRow(
            label = "Transaction Date",
            value = DateUtils.formatDate(selectedTimestamp, LocalDateFormat.current),
            icon = {
                Icon(
                    imageVector = Icons.Outlined.CalendarMonth,
                    contentDescription = null,
                    tint = themeTabColor,
                    modifier = Modifier.size(20.dp)
                )
            },
            onClick = onDatePickerClick
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Amount Input with Keyboard & Calculator
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Amount ($currencySymbol)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            val currencyVisualTransformation = rememberCurrencyVisualTransformation()
            OutlinedTextField(
                value = amountText,
                onValueChange = { input ->
                    onAmountChange(
                        NumericInputGrouping.sanitizeDecimalInput(
                            input,
                            maxDecimals = 2
                        )
                    )
                },
                prefix = {
                    Text(
                        "$currencySymbol ",
                        fontWeight = FontWeight.Bold,
                        color = themeTabColor,
                        fontSize = 18.sp
                    )
                },
                trailingIcon = {
                    IconButton(onClick = onCalculatorClick) {
                        Icon(
                            imageVector = Icons.Filled.Calculate,
                            contentDescription = "Open Calculator",
                            tint = themeTabColor
                        )
                    }
                },
                placeholder = {
                    Text(
                        "0.00",
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 18.sp
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                visualTransformation = currencyVisualTransformation,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = themeTabColor,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
