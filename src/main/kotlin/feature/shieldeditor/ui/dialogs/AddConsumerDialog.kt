package feature.shieldeditor.ui.dialogs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun AddConsumerDialog(
    onDismiss: () -> Unit,
    onConfirm: (count: Int, isReserve: Boolean) -> Unit
) {
    var addCountStr by remember { mutableStateOf("1") }
    var isReserve by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Добавить столбцы") },
        text = {
            Column {
                OutlinedTextField(
                    value = addCountStr,
                    onValueChange = { input ->
                        if (input.all { it.isDigit() }) addCountStr = input
                    },
                    label = { Text("Количество") },
                    singleLine = true
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { isReserve = false }
                ) {
                    RadioButton(selected = !isReserve, onClick = { isReserve = false })
                    Spacer(Modifier.width(6.dp))
                    Text("Потребитель")
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { isReserve = true }
                ) {
                    RadioButton(selected = isReserve, onClick = { isReserve = true })
                    Spacer(Modifier.width(6.dp))
                    Text("Резерв")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val count = addCountStr.toIntOrNull() ?: 0
                onConfirm(count, isReserve)
            }) {
                Text("Добавить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}