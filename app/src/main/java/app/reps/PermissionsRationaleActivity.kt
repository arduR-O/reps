package app.reps

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.reps.ui.components.HairlineCard
import app.reps.ui.theme.RepsTheme

/**
 * Display Health Connect permission rationale for Android 13 and Android 14+.
 *
 * Handles both `androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE` and
 * `android.intent.action.VIEW_PERMISSION_USAGE` via `ViewPermissionUsageActivity`.
 */
class PermissionsRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RepsTheme {
                Scaffold { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(
                            text = "Reps & Health Connect",
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        HairlineCard {
                            Text(
                                text = "Why Reps uses Health Connect",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "• Steps (Read): Aggregates your local yesterday and today step totals for cut tracking and confirms morning wake-ups for automatic sleep detection.\n" +
                                    "• Workouts & Weight (Optional Write): Only requested if you toggle optional Health Connect write-back on in Sync & Backup.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                        HairlineCard {
                            Text(
                                text = "Local-First Privacy",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "All data stays on your device in SQLite unless you explicitly configure your own personal HTTPS/Apps Script webhook URL.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                        Button(onClick = { finish() }) {
                            Text("Close")
                        }
                    }
                }
            }
        }
    }
}
