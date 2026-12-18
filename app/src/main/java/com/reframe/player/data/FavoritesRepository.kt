package com.reframe.player.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Stores the user's favourite ("collected") video keys. The set is tiny, so it lives in private
 * SharedPreferences rather than a database table; updates are applied to the in-memory flow
 * immediately and persisted asynchronously, keeping the player button snappy.
 */
class FavoritesRepository(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _favorites = MutableStateFlow(read())

    /** Keys of all favourited videos; updated as soon as the user toggles a favourite. */
    val favorites: StateFlow<Set<String>> = _favorites.asStateFlow()

    fun isFavorite(videoKey: String): Boolean = videoKey in _favorites.value

    fun setFavorite(videoKey: String, favorite: Boolean) {
        val current = _favorites.value
        val next = if (favorite) current + videoKey else current - videoKey
        if (next == current) return
        _favorites.value = next
        prefs.edit().putStringSet(KEY_FAVORITES, HashSet(next)).apply()
    }

    /** Flips the favourite state of [videoKey] and returns the new state. */
    fun toggle(videoKey: String): Boolean {
        val favorite = videoKey !in _favorites.value
        setFavorite(videoKey, favorite)
        return favorite
    }

    private fun read(): Set<String> =
        prefs.getStringSet(KEY_FAVORITES, emptySet())?.toSet() ?: emptySet()

    private companion object {
        const val PREFS_NAME = "reframe_favorites"
        const val KEY_FAVORITES = "favorite_keys"
    }
}
