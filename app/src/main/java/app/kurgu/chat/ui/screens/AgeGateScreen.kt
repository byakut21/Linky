package app.kurgu.chat.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.Year

/**
 * Kişisel kullanım için öz-beyan yaş kapısı.
 * Not: Bu gerçek bir kimlik doğrulaması değildir; uygulama dağıtılacaksa (ör. Play Store)
 * mağaza politikalarına uygun bir yaş doğrulama çözümü gerekir.
 */
@Composable
fun AgeGateScreen(onAccept: () -> Unit) {
    var birthYear by rememberSaveable { mutableStateOf("") }
    var confirmed by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Card(modifier = Modifier.padding(8.dp)) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "18+ Yaş Onayı",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text("Bu uygulama yetişkinlere yönelik içerik barındırır ve yalnızca 18 yaşından büyükler içindir.")
                OutlinedTextField(
                    value = birthYear,
                    onValueChange = { v -> birthYear = v.filter { it.isDigit() }.take(4); error = null },
                    label = { Text("Doğum yılınız") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = confirmed, onCheckedChange = { confirmed = it })
                    Text("18 yaşından büyük olduğumu ve yalnızca kurgusal yetişkin karakterlerle kullanacağımı onaylıyorum.")
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Button(
                    enabled = confirmed && birthYear.length == 4,
                    onClick = {
                        val year = birthYear.toIntOrNull()
                        val currentYear = Year.now().value
                        when {
                            year == null || year < 1900 || year > currentYear -> error = "Geçerli bir yıl girin."
                            currentYear - year < 18 -> error = "Bu uygulamayı kullanmak için 18 yaşından büyük olmalısınız."
                            else -> onAccept()
                        }
                    }
                ) {
                    Text("Devam Et")
                }
            }
        }
    }
}
