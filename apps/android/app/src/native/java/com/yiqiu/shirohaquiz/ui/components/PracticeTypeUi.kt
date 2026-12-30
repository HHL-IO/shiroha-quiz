package com.yiqiu.shirohaquiz.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.automirrored.rounded.ShortText
import androidx.compose.material.icons.automirrored.rounded.Subject
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.JoinFull
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.ui.graphics.vector.ImageVector
import com.yiqiu.shirohaquiz.state.PracticeTypeBucket

fun PracticeTypeBucket.icon(): ImageVector = when (this) {
    PracticeTypeBucket.JUDGE -> Icons.AutoMirrored.Rounded.FactCheck
    PracticeTypeBucket.SINGLE -> Icons.Rounded.RadioButtonChecked
    PracticeTypeBucket.MULTIPLE -> Icons.Rounded.CheckBox
    PracticeTypeBucket.MATCHING -> Icons.Rounded.JoinFull
    PracticeTypeBucket.CLOZE -> Icons.AutoMirrored.Rounded.Subject
    PracticeTypeBucket.BLANK -> Icons.AutoMirrored.Rounded.ShortText
    PracticeTypeBucket.SHORT -> Icons.Rounded.EditNote
}
