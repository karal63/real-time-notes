package com.example.real_time_notes

import android.content.DialogInterface
import android.util.Log
import android.view.Gravity
import android.view.View
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.PopupMenu
import com.google.android.gms.tasks.Task
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

internal class NoteActions(
    private val activity: AppCompatActivity,
    private val db: FirebaseFirestore
) {
    private val auth = FirebaseAuth.getInstance()
    private var dialog: AlertDialog? = null

    fun canManage(note: Note): Boolean = note.isOwnedBy(auth.currentUser?.uid)

    fun showMenu(
        anchor: View,
        note: Note,
        onDetailsSaved: (Note) -> Unit = {},
        onDeleting: ((Task<Void>) -> Unit)? = null
    ): Boolean {
        if (!canManage(note) || !anchor.isAttachedToWindow) return false

        val menu = PopupMenu(activity, anchor, Gravity.END)
        menu.inflate(R.menu.note_actions)
        menu.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_edit_note_details -> {
                    showEditDialog(note, onDetailsSaved)
                    true
                }
                R.id.action_delete_note -> {
                    showDeleteDialog(note, onDeleting)
                    true
                }
                else -> false
            }
        }
        menu.show()
        return true
    }

    fun dismissDialog() {
        dialog?.dismiss()
    }

    private fun showEditDialog(note: Note, onSaved: (Note) -> Unit) {
        val form = activity.layoutInflater.inflate(R.layout.dialog_edit_note_details, null)
        val title = form.findViewById<EditText>(R.id.note_name_input)
        val description = form.findViewById<EditText>(R.id.note_description_input)
        val isPublic = form.findViewById<CompoundButton>(R.id.allow_others_switch)
        title.setText(note.title)
        description.setText(note.description)
        isPublic.isChecked = note.isPublic

        val editDialog = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.edit_note_details)
            .setView(form)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.save_note_details, null)
            .create()

        // remind what this means
        showDialog(editDialog) {
            val newTitle = title.text.toString().trim()
            if (newTitle.isEmpty()) {
                title.error = activity.getString(R.string.note_name_required)
                title.requestFocus()
                return@showDialog
            }

            val newDescription = description.text.toString().trim()
            val newVisibility = isPublic.isChecked
            val changes = buildMap<String, Any> {
                if (newTitle != note.title) put("title", newTitle)
                if (newDescription != note.description) put("description", newDescription)
                if (newVisibility != note.isPublic) put("isPublic", newVisibility)
            }
            if (changes.isEmpty()) {
                editDialog.dismiss()
                return@showDialog
            }

            editDialog.setWriting(true, R.string.saving_note_details)
            title.isEnabled = false
            description.isEnabled = false
            isPublic.isEnabled = false
            val document = db.collection("notes").document(note.id)
            document.update(changes).addOnCompleteListener { task ->
                if (!editDialog.isShowing) return@addOnCompleteListener
                if (task.isSuccessful) {
                    editDialog.dismiss()
                    val updatedNote = note.copy(
                        title = newTitle,
                        description = newDescription,
                        isPublic = newVisibility
                    )
                    onSaved(updatedNote)
                } else {
                    editDialog.setWriting(false, R.string.save_note_details)
                    title.isEnabled = true
                    description.isEnabled = true
                    isPublic.isEnabled = true
                    showWriteError(R.string.note_save_failed, task.exception)
                }
            }
        }
    }

    private fun showDeleteDialog(note: Note, onDeleting: ((Task<Void>) -> Unit)?) {
        val title = note.title.ifBlank { activity.getString(R.string.untitled_note) }
        val deleteDialog = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.delete_note)
            .setMessage(activity.getString(R.string.delete_note_confirmation, title))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.delete_note, null)
            .create()

        showDialog(deleteDialog) {
            deleteDialog.setWriting(true, R.string.deleting_note)
            val deletion = db.collection("notes").document(note.id).delete()
            onDeleting?.invoke(deletion)
            deletion.addOnCompleteListener { task ->
                if (!deleteDialog.isShowing) return@addOnCompleteListener
                deleteDialog.dismiss()
                if (onDeleting == null && !task.isSuccessful) {
                    showWriteError(R.string.note_delete_failed, task.exception)
                }
            }
        }
        deleteDialog.getButton(DialogInterface.BUTTON_POSITIVE)?.let { button ->
            button.setTextColor(MaterialColors.getColor(button, com.google.android.material.R.attr.colorError))
        }
    }

    private fun showDialog(newDialog: AlertDialog, submit: () -> Unit) {
        if (activity.isFinishing || activity.isDestroyed || dialog?.isShowing == true) return
        dialog = newDialog
        newDialog.setOnDismissListener {
            if (dialog === newDialog) dialog = null
        }
        newDialog.setOnShowListener {
            newDialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener { submit() }
        }
        newDialog.show()
    }

    private fun AlertDialog.setWriting(writing: Boolean, label: Int) {
        setCancelable(!writing)
        getButton(DialogInterface.BUTTON_NEGATIVE).isEnabled = !writing
        getButton(DialogInterface.BUTTON_POSITIVE).apply {
            isEnabled = !writing
            setText(label)
        }
    }

    fun showWriteError(message: Int, error: Exception?) {
        Log.e("NoteActions", activity.getString(message), error)
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
    }
}
