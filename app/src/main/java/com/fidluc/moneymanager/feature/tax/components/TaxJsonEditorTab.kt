package com.fidluc.moneymanager.feature.tax.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Tab content for raw JSON editing of income tax bracket structures with 1-tap clipboard actions.
 */
@Composable
fun TaxJsonEditorTab(
    rawBracketsJson: String,
    onRawBracketsJsonChange: (String) -> Unit,
    jsonError: String?,
    modifier: Modifier = Modifier
) {
    val clipboardManager = LocalClipboardManager.current

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "RAW INCOME TAX BRACKETS (JSON)",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 1.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        clipboardManager.setText(AnnotatedString(rawBracketsJson))
                    },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Copy JSON", fontSize = 11.sp)
                }
                OutlinedButton(
                    onClick = {
                        clipboardManager.getText()?.text?.let { pasted ->
                            if (pasted.isNotBlank()) {
                                onRawBracketsJsonChange(pasted)
                            }
                        }
                    },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Paste JSON", fontSize = 11.sp)
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedTextField(
            value = rawBracketsJson,
            onValueChange = onRawBracketsJsonChange,
            label = { Text("Brackets JSON") },
            isError = jsonError != null,
            minLines = 4,
            maxLines = 8,
            modifier = Modifier.fillMaxWidth()
        )
        if (jsonError != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = jsonError,
                color = MaterialTheme.colorScheme.error,
                fontSize = 11.sp
            )
        }
    }
}
