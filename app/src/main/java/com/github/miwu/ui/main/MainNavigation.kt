package com.github.miwu.ui.main

import android.content.Context
import android.content.Intent
import com.github.miwu.BuildConfig
import com.github.miwu.ui.edit.EditSceneActivity
import com.github.miwu.ui.login.LoginActivity

internal const val ACTION_EDIT_FAVORITES = "${BuildConfig.APPLICATION_ID}.action.EditFavoriteActivity"
internal const val ACTION_EDIT_SCENES = "${BuildConfig.APPLICATION_ID}.action.EditSceneActivity"

// Only carry known Tile actions through login. Never forward external extras or flags.
internal fun Context.loginIntent(source: Intent): Intent = Intent(this, LoginActivity::class.java).apply {
    action = source.action?.takeIf { it == ACTION_EDIT_FAVORITES || it == ACTION_EDIT_SCENES }
}

internal fun Context.destinationIntent(source: Intent): Intent = when (source.action) {
    ACTION_EDIT_SCENES -> Intent(this, EditSceneActivity::class.java)
    ACTION_EDIT_FAVORITES -> Intent(this, MainActivity::class.java)
        .setAction(ACTION_EDIT_FAVORITES)
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    else -> Intent(this, MainActivity::class.java)
}
