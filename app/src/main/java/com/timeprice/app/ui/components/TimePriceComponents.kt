package com.timeprice.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.timeprice.app.domain.model.RecognitionStatus
import com.timeprice.app.ui.theme.Accent
import com.timeprice.app.ui.theme.Cream
import com.timeprice.app.ui.theme.Danger
import com.timeprice.app.ui.theme.DangerSoft
import com.timeprice.app.ui.theme.Forest
import com.timeprice.app.ui.theme.Gold
import com.timeprice.app.ui.theme.Good
import com.timeprice.app.ui.theme.GoodSoft
import com.timeprice.app.ui.theme.GoldSoft
import com.timeprice.app.ui.theme.Ink
import com.timeprice.app.ui.theme.Line
import com.timeprice.app.ui.theme.Muted
import com.timeprice.app.ui.theme.Paper
import com.timeprice.app.ui.theme.Pine
import com.timeprice.app.ui.theme.Sand
import com.timeprice.app.ui.theme.White

@Composable
fun TimePriceLogo(size: Dp = 44.dp, dark: Boolean = true) {
    Canvas(modifier = Modifier.size(size).semantics { contentDescription = "时价标志" }) {
        val r = this.size.minDimension / 2f
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        drawCircle(if (dark) Pine else Gold, r, center)
        drawCircle(
            color = if (dark) Gold.copy(alpha = 0.28f) else Pine.copy(alpha = 0.18f),
            radius = r * 0.88f,
            center = center,
            style = Stroke(width = r * 0.07f)
        )
        val w = r * 0.72f
        val h = r * 0.92f
        val top = center.y - h / 2f
        val bottom = center.y + h / 2f
        val cream = if (dark) White else Pine
        drawLine(cream, Offset(center.x - w, top), Offset(center.x + w, top), r * 0.17f, StrokeCap.Round)
        drawLine(cream, Offset(center.x - w, bottom), Offset(center.x + w, bottom), r * 0.17f, StrokeCap.Round)
        val upper = Path().apply {
            moveTo(center.x - w * 0.76f, top)
            lineTo(center.x + w * 0.76f, top)
            lineTo(center.x + w * 0.08f, center.y)
            lineTo(center.x - w * 0.08f, center.y)
            close()
        }
        drawPath(upper, if (dark) Gold else Pine)
        val lower = Path().apply {
            moveTo(center.x - w * 0.08f, center.y)
            lineTo(center.x + w * 0.08f, center.y)
            lineTo(center.x + w * 0.76f, bottom)
            lineTo(center.x - w * 0.76f, bottom)
            close()
        }
        drawPath(lower, cream.copy(alpha = 0.88f))
        drawCircle(if (dark) Accent else White, r * 0.105f, Offset(center.x, center.y))
    }
}

@Composable
fun CardSurface(
    modifier: Modifier = Modifier,
    color: Color = Paper,
    borderColor: Color = Line,
    corner: Dp = 24.dp,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(corner),
        color = color,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 0.dp
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun PrimaryAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = Pine
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(54.dp),
        enabled = enabled,
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = color,
            contentColor = White,
            disabledContainerColor = Sand,
            disabledContentColor = Muted
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun SecondaryAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = Pine
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(50.dp),
        enabled = enabled,
        shape = RoundedCornerShape(17.dp),
        border = BorderStroke(1.dp, if (enabled) Line else Sand),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = contentColor)
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun ScreenHeader(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            Surface(
                onClick = onBack,
                shape = CircleShape,
                color = Paper,
                border = BorderStroke(1.dp, Line),
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("‹", fontSize = 31.sp, color = Pine, modifier = Modifier.padding(bottom = 3.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineMedium, color = Ink)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 2.dp))
            }
        }
        if (trailing != null) trailing()
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
        color = Muted,
        modifier = modifier.padding(start = 4.dp, bottom = 8.dp)
    )
}

@Composable
fun StatusPill(status: RecognitionStatus, modifier: Modifier = Modifier) {
    val (foreground, background) = when (status) {
        RecognitionStatus.RUNNING -> Good to GoodSoft
        RecognitionStatus.PAUSED, RecognitionStatus.WAITING_PERMISSION, RecognitionStatus.STARTING -> Color(0xFF8A5B12) to GoldSoft
        RecognitionStatus.ERROR -> Danger to DangerSoft
        RecognitionStatus.IDLE -> Muted to Sand
    }
    Row(
        modifier = modifier
            .background(background, RoundedCornerShape(50))
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(Modifier.size(7.dp).background(foreground, CircleShape))
        Text(status.label, style = MaterialTheme.typography.labelSmall, color = foreground, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun InfoRow(
    label: String,
    value: String,
    valueColor: Color = Ink,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.labelMedium, color = valueColor, textAlign = TextAlign.End)
        if (action != null) action()
    }
}

@Composable
fun ThinDivider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Line.copy(alpha = 0.7f)))
}

@Composable
fun SelectPill(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = if (selected) Pine else Paper,
        border = BorderStroke(1.dp, if (selected) Pine else Line)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            color = if (selected) White else Ink,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center
        )
    }
}
