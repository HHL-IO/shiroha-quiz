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
import com.yiqiu.shirohaquiz.importer.model.QuestionType
import com.yiqiu.shirohaquiz.state.PracticeTypeBucket

fun QuestionType.typeIcon(): ImageVector = when (this) {
    QuestionType.JUDGE -> Icons.AutoMirrored.Rounded.FactCheck
    QuestionType.SINGLE -> Icons.Rounded.RadioButtonChecked
    QuestionType.MULTIPLE -> Icons.Rounded.CheckBox
    QuestionType.CLOZE -> Icons.AutoMirrored.Rounded.Subject
    QuestionType.BLANK -> Icons.AutoMirrored.Rounded.ShortText
    QuestionType.SHORT -> Icons.Rounded.EditNote
}

fun PracticeTypeBucket.icon(): ImageVector = when (this) {
    PracticeTypeBucket.JUDGE -> Icons.AutoMirrored.Rounded.FactCheck
    PracticeTypeBucket.SINGLE -> Icons.Rounded.RadioButtonChecked
    PracticeTypeBucket.MULTIPLE -> Icons.Rounded.CheckBox
    PracticeTypeBucket.MATCHING -> Icons.Rounded.JoinFull
    PracticeTypeBucket.CLOZE -> Icons.AutoMirrored.Rounded.Subject
    PracticeTypeBucket.BLANK -> Icons.AutoMirrored.Rounded.ShortText
    PracticeTypeBucket.SHORT -> Icons.Rounded.EditNote
}
