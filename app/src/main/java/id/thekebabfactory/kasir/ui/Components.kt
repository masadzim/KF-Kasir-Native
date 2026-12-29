package id.thekebabfactory.kasir.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.thekebabfactory.kasir.KasirViewModel
import id.thekebabfactory.kasir.data.DialogSpec
import id.thekebabfactory.kasir.data.ToastMsg
import id.thekebabfactory.kasir.ui.theme.InterFamily
import id.thekebabfactory.kasir.ui.theme.KfBg
import id.thekebabfactory.kasir.ui.theme.KfBorder
import id.thekebabfactory.kasir.ui.theme.KfBorderDark
import id.thekebabfactory.kasir.ui.theme.KfGreen
import id.thekebabfactory.kasir.ui.theme.KfGreenBase
import id.thekebabfactory.kasir.ui.theme.KfGreenDark
import id.thekebabfactory.kasir.ui.theme.KfMuted
import id.thekebabfactory.kasir.ui.theme.KfMutedLight
import id.thekebabfactory.kasir.ui.theme.KfOrange
import id.thekebabfactory.kasir.ui.theme.KfOrangeBase
import id.thekebabfactory.kasir.ui.theme.KfOrangeLight
import id.thekebabfactory.kasir.ui.theme.KfRed
import id.thekebabfactory.kasir.ui.theme.KfRedBase
import id.thekebabfactory.kasir.ui.theme.KfRedLight
import id.thekebabfactory.kasir.ui.theme.KfSurface
import id.thekebabfactory.kasir.ui.theme.KfText
import kotlinx.coroutines.delay

data class ThreeDStyle(
    val top: Color,
    val bottom: Color,
    val base: Color,
    val content: Color = Color.White,
    val border: Color? = null,
    val radius: Dp = 14.dp,
    val depth: Dp = 3.dp
)

val Orange3D = ThreeDStyle(KfOrangeLight, KfOrange, KfOrangeBase)
val Green3D = ThreeDStyle(KfGreenDark, Color(0xFF008A4C), KfGreenBase)
val Red3D = ThreeDStyle(KfRedLight, Color(0xFFD92D20), KfRedBase)
val White3D = ThreeDStyle(
    top = Color.White,
    bottom = Color.White,
    base = Color(0xFFDCE3EC),
    content = Color(0xFF334155),
    border = Color(0xFFE8EDF3)
)

/** Tombol 3D ala Gojek seperti di PWA (gradient, alas gelap, efek tekan). */
@Composable
fun ThreeDButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ThreeDStyle = Orange3D,
    enabled: Boolean = true,
    fontSize: TextUnit = 14.sp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    icon: (@Composable () -> Unit)? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val offset by animateDpAsState(
        targetValue = if (pressed && enabled) 2.dp else 0.dp,
        label = "threeD"
    )
    val shape = RoundedCornerShape(style.radius)
    val topColor = if (enabled) style.top else Color(0xFFE2E8F0)
    val bottomColor = if (enabled) style.bottom else Color(0xFFCBD5E1)
    val baseColor = if (enabled) style.base else Color(0xFF94A3B8)
    val contentColor = if (enabled) style.content else Color(0xFF94A3B8)

    Box(
        modifier = modifier
            .clip(shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        // Alas 3D (bagian gelap di bawah tombol)
        Box(
            Modifier
                .matchParentSize()
                .padding(top = style.depth)
                .clip(shape)
                .background(baseColor)
        )
        // Muka tombol bergradien, ikut turun saat ditekan
        Box(
            Modifier
                .matchParentSize()
                .offset(y = offset)
                .clip(shape)
                .background(Brush.verticalGradient(listOf(topColor, bottomColor)))
                .then(
                    if (style.border != null) Modifier.border(1.dp, style.border, shape)
                    else Modifier
                )
        )
        Row(
            modifier = Modifier
                .offset(y = offset)
                .padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                icon()
                if (text.isNotEmpty()) Spacer(Modifier.width(6.dp))
            }
            if (text.isNotEmpty()) {
                Text(
                    text = text,
                    color = contentColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = fontSize,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun Chip3D(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ThreeDButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        style = if (selected) Orange3D.copy(radius = 12.dp, depth = 2.5.dp)
        else White3D.copy(radius = 12.dp, depth = 2.5.dp),
        fontSize = 13.sp,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp)
    )
}

@Composable
fun CategoryChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) Color(0xFF111827) else Color.White)
            .border(1.dp, if (selected) Color(0xFF111827) else KfBorder, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            text = text,
            color = if (selected) Color.White else KfMuted,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            maxLines = 1
        )
    }
}

@Composable
fun KfTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    label: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    singleLine: Boolean = true,
    minLines: Int = 1,
    trailingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        singleLine = singleLine,
        minLines = minLines,
        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = InterFamily, fontSize = 15.sp, color = KfText),
        placeholder = {
            if (placeholder.isNotEmpty()) {
                Text(placeholder, color = KfMutedLight, fontSize = 14.sp)
            }
        },
        label = label?.let {
            { Text(it, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
        },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        visualTransformation = visualTransformation,
        trailingIcon = trailingIcon,
        shape = RoundedCornerShape(11.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = KfOrange,
            unfocusedBorderColor = KfBorderDark,
            disabledBorderColor = KfBorder,
            focusedContainerColor = Color.White,
            unfocusedContainerColor = Color.White,
            disabledContainerColor = Color(0xFFF8FAFC),
            cursorColor = KfOrange,
            focusedLabelColor = KfOrange,
            unfocusedLabelColor = KfMuted
        )
    )
}

@Composable
fun WhiteCard(
    modifier: Modifier = Modifier,
    padding: Dp = 18.dp,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = Color.White,
        shadowElevation = 0.dp
    ) {
        Box(Modifier.padding(padding)) { content() }
    }
}

@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = KfMuted, fontSize = 14.sp, textAlign = TextAlign.Center)
    }
}

@Composable
fun DividerLine(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(KfBorder)
    )
}

@Composable
fun ToastHost(toast: ToastMsg?, onTimeout: (Long) -> Unit) {
    var shown by remember { mutableStateOf<ToastMsg?>(null) }
    LaunchedEffect(toast?.id) {
        val current = toast
        if (current != null) {
            shown = current
            delay(2500)
            if (shown?.id == current.id) {
                shown = null
                onTimeout(current.id)
            }
        }
    }
    if (shown != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 86.dp, start = 16.dp, end = 16.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0xFF1E293B),
                shadowElevation = 8.dp
            ) {
                Text(
                    text = shown!!.text,
                    color = Color.White,
                    fontSize = 13.5.sp,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun AppDialogHost(vm: KasirViewModel) {
    val spec: DialogSpec = vm.dialog ?: return
    AlertDialog(
        onDismissRequest = {
            val d = spec.onDismiss
            vm.dialog = null
            d?.invoke()
        },
        containerColor = Color.White,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(spec.title, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = KfText)
        },
        text = {
            Text(spec.message, fontSize = 14.sp, color = Color(0xFF334155), lineHeight = 21.sp)
        },
        confirmButton = {
            TextButton(onClick = {
                vm.dialog = null
                spec.onConfirm?.invoke()
            }) {
                Text(
                    spec.confirmText,
                    color = KfOrange,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        },
        dismissButton = spec.dismissText?.let { label ->
            {
                TextButton(onClick = {
                    val d = spec.onDismiss
                    vm.dialog = null
                    d?.invoke()
                }) {
                    Text(label, color = KfMuted, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
            }
        }
    )
}

@Composable
fun StatusDot(online: Boolean) {
    Box(
        modifier = Modifier
            .width(9.dp)
            .height(9.dp)
            .clip(RoundedCornerShape(50))
            .background(if (online) KfGreen else KfRed)
    )
}
