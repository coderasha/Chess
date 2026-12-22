package com.chessking.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessking.app.ui.theme.GoldLight
import com.chessking.app.ui.theme.Ivory
import com.chessking.app.ui.theme.Muted
import com.chessking.app.ui.theme.SurfaceRaised
import java.util.Locale

/** The flag emoji for an ISO country code, which is its two letters as regional indicators. */
fun countryFlag(code: String): String =
    code.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")

fun countryName(code: String): String = Locale("", code).displayCountry

/** "1240", or "1240?" while the rating is still settling. */
fun formatRating(rating: Int, provisional: Boolean = false): String = if (provisional) "$rating?" else "$rating"

@Composable
fun CountryPicker(onPick: (String?) -> Unit, onDismiss: () -> Unit) {
    var search by remember { mutableStateOf("") }
    val countries = remember { Locale.getISOCountries().map { it to countryName(it) }.sortedBy { it.second } }
    val matches = countries.filter { it.second.contains(search.trim(), ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceRaised,
        title = { Text("Your country", color = Ivory) },
        text = {
            Column {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Search") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.height(320.dp)) {
                    items(matches, key = { it.first }) { (code, name) ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onPick(code) }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(countryFlag(code), fontSize = 22.sp)
                            Spacer(Modifier.width(14.dp))
                            Text(name, color = Ivory, fontSize = 15.sp)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = GoldLight) } },
        dismissButton = { TextButton(onClick = { onPick(null) }) { Text("Don't show a flag", color = Muted) } },
    )
}
