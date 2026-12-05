package com.skplayer.app.monetization

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The Go Ad-Free sheet.
 *
 * It renders from [MonetizationState] only, so it is identical in every build type; whether the
 * purchase can actually happen is decided by the bridge behind it. The price string is whatever
 * Google Play returned — there is no price constant in this file.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoAdFreeSheet(
    bridge: MonetizationBridge,
    onClose: () -> Unit,
) {
    val state by bridge.state.collectAsState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val activity = LocalContext.current as? android.app.Activity

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = Color(0xFF0B1626),
        contentColor = Color(0xFFE9F1FA),
        scrimColor = Color(0x99040A14),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF123049)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Star,
                        contentDescription = null,
                        tint = Color(0xFF4FC3F7),
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "Go Ad-Free",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFE9F1FA),
                    )
                    Text(
                        "One-time payment · no subscription",
                        fontSize = 12.sp,
                        color = Color(0xFF9FB3C8),
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            when (state.entitlement) {
                Entitlement.ACTIVE -> StatusCard(
                    text = state.statusLine,
                    positive = true,
                )

                Entitlement.PENDING -> StatusCard(text = state.statusLine, positive = false)

                Entitlement.REVOKED, Entitlement.NONE, Entitlement.ERROR, Entitlement.UNKNOWN ->
                    PurchaseBody(state = state)
            }

            state.failure?.let { failure ->
                Spacer(Modifier.height(12.dp))
                Text(
                    BillingMessages.message(failure),
                    fontSize = 13.sp,
                    color = Color(0xFFFFB4A9),
                )
            }

            Spacer(Modifier.height(18.dp))

            when (state.entitlement) {
                Entitlement.ACTIVE, Entitlement.PENDING -> Unit

                else -> {
                    Button(
                        onClick = { activity?.let { bridge.startPurchase(it) } },
                        enabled = state.price != null && !state.checking,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .semantics {
                                contentDescription =
                                    state.price?.let { "Remove ads for $it" } ?: "Remove ads"
                            },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF1976D2),
                            contentColor = Color.White,
                            disabledContainerColor = Color(0xFF16324A),
                            disabledContentColor = Color(0xFF7F94A8),
                        ),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(
                            state.price?.let { "Remove ads · $it" } ?: "Checking price…",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }

            OutlinedButton(
                onClick = { bridge.restore() },
                enabled = !state.checking,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("Restore purchase", fontSize = 14.sp, color = Color(0xFFB9CCDD))
            }

            if (state.privacyOptionsRequired) {
                TextButton(
                    onClick = { activity?.let { bridge.showPrivacyOptions(it) } },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Privacy options", fontSize = 13.sp, color = Color(0xFF8FB3CF))
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                "Ads help keep SK Player free. Your videos, file names and folders are never sent " +
                    "to advertisers.",
                fontSize = 11.sp,
                color = Color(0xFF7F94A8),
            )
        }
    }
}

@Composable
private fun PurchaseBody(state: MonetizationState) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF0F2033))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(state.statusLine, fontSize = 14.sp, color = Color(0xFFE9F1FA))
        listOf(
            "Remove the library banner",
            "Every player feature stays free",
            "Pay once — it never renews",
        ).forEach { line ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = Color(0xFF4FC3F7),
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(line, fontSize = 13.sp, color = Color(0xFFB9CCDD))
            }
        }
        if (state.cached) {
            Text(
                "Verified earlier. Google Play will be asked again when it is reachable.",
                fontSize = 11.sp,
                color = Color(0xFF8FB3CF),
            )
        }
    }
}

@Composable
private fun StatusCard(text: String, positive: Boolean) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (positive) Color(0xFF102C22) else Color(0xFF2A2116))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (positive) Icons.Filled.CheckCircle else Icons.Filled.Star,
            contentDescription = null,
            tint = if (positive) Color(0xFF66BB6A) else Color(0xFFFFC107),
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(text, fontSize = 14.sp, color = Color(0xFFE9F1FA))
    }
}

