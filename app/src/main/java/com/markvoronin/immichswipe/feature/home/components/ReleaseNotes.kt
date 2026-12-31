package com.markvoronin.immichswipe.feature.home.components

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GppMaybe
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MotionPhotosOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PhotoAlbum
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PhotoSizeSelectSmall
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RawOn
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Swipe
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.ui.graphics.vector.ImageVector
import com.markvoronin.immichswipe.R

/** One thing a release brought. With [leadsToStyles] it comes with a button to choose an app style. */
internal class NewsItem(
    val icon: ImageVector,
    @param:StringRes val title: Int,
    @param:StringRes val text: Int,
    val leadsToStyles: Boolean = false
)

/** What a release brought, the most exciting first. Its small [updates], such as 4.5.1 for 4.5.0, are told about below it. */
internal class ReleaseNotes(val version: String, vararg val items: NewsItem, val updates: List<ReleaseNotes> = emptyList())

/** The releases that the "What's new" popup tells about, the newest first. */
internal val AllReleaseNotes = listOf(
    ReleaseNotes(
        "5.1.0",
        NewsItem(Icons.Default.People, R.string.notes_5_1_0_shared_title, R.string.notes_5_1_0_shared_text),
        NewsItem(Icons.Default.VisibilityOff, R.string.notes_5_1_0_buttons_title, R.string.notes_5_1_0_buttons_text),
        NewsItem(Icons.Default.Hd, R.string.notes_5_1_0_resolution_title, R.string.notes_5_1_0_resolution_text),
        NewsItem(Icons.Default.Swipe, R.string.notes_5_1_0_swiping_title, R.string.notes_5_1_0_swiping_text),
        NewsItem(Icons.Default.BugReport, R.string.notes_5_1_0_fixes_title, R.string.notes_5_1_0_fixes_text),
        NewsItem(Icons.Default.Dns, R.string.notes_5_1_0_server_title, R.string.notes_5_1_0_server_text)
    ),
    ReleaseNotes(
        "5.0.0",
        NewsItem(Icons.Default.Palette, R.string.whats_new_styles_title, R.string.whats_new_styles_text, leadsToStyles = true),
        NewsItem(Icons.Default.CloudSync, R.string.whats_new_sync_title, R.string.whats_new_sync_text),
        NewsItem(Icons.Default.Delete, R.string.whats_new_albums_title, R.string.whats_new_albums_text),
        NewsItem(Icons.Default.Swipe, R.string.whats_new_swiping_title, R.string.whats_new_swiping_text),
        NewsItem(Icons.Default.PhotoSizeSelectSmall, R.string.whats_new_buttons_title, R.string.whats_new_buttons_text),
        NewsItem(Icons.Default.CloudDone, R.string.whats_new_fixes_title, R.string.whats_new_fixes_text)
    ),
    ReleaseNotes(
        "4.9.0",
        NewsItem(Icons.Default.Face, R.string.notes_4_9_0_people_title, R.string.notes_4_9_0_people_text),
        NewsItem(Icons.Default.PhotoAlbum, R.string.notes_4_9_0_albums_title, R.string.notes_4_9_0_albums_text),
        NewsItem(Icons.AutoMirrored.Filled.RotateRight, R.string.notes_4_9_0_rotation_title, R.string.notes_4_9_0_rotation_text),
        NewsItem(Icons.Default.Speed, R.string.notes_4_9_0_speed_title, R.string.notes_4_9_0_speed_text),
        NewsItem(Icons.Default.BugReport, R.string.notes_4_9_0_fixes_title, R.string.notes_4_9_0_fixes_text)
    ),
    ReleaseNotes(
        "4.8.0",
        NewsItem(Icons.Default.MotionPhotosOn, R.string.notes_4_8_0_live_title, R.string.notes_4_8_0_live_text),
        NewsItem(Icons.Default.Star, R.string.notes_4_8_0_rating_title, R.string.notes_4_8_0_rating_text),
        NewsItem(Icons.Default.PhotoAlbum, R.string.notes_4_8_0_album_title, R.string.notes_4_8_0_album_text),
        NewsItem(Icons.Default.Tune, R.string.notes_4_8_0_settings_title, R.string.notes_4_8_0_settings_text)
    ),
    ReleaseNotes(
        "4.7.0",
        NewsItem(Icons.Default.Swipe, R.string.notes_4_7_0_actions_title, R.string.notes_4_7_0_actions_text),
        NewsItem(Icons.Default.AddPhotoAlternate, R.string.notes_4_7_0_album_title, R.string.notes_4_7_0_album_text),
        NewsItem(Icons.Default.EditNote, R.string.notes_4_7_0_description_title, R.string.notes_4_7_0_description_text),
        NewsItem(Icons.Default.Dns, R.string.notes_4_7_0_servers_title, R.string.notes_4_7_0_servers_text),
        NewsItem(Icons.Default.Key, R.string.notes_4_7_0_permissions_title, R.string.notes_4_7_0_permissions_text)
    ),
    ReleaseNotes(
        "4.6.0",
        NewsItem(Icons.Default.Animation, R.string.notes_4_6_0_transitions_title, R.string.notes_4_6_0_transitions_text),
        NewsItem(Icons.Default.Fullscreen, R.string.notes_4_6_0_viewer_title, R.string.notes_4_6_0_viewer_text),
        NewsItem(Icons.Default.VisibilityOff, R.string.notes_4_6_0_controls_title, R.string.notes_4_6_0_controls_text),
        NewsItem(Icons.Default.ContentCopy, R.string.notes_4_6_0_duplicates_title, R.string.notes_4_6_0_duplicates_text),
        NewsItem(Icons.Default.Speed, R.string.notes_4_6_0_speed_title, R.string.notes_4_6_0_speed_text)
    ),
    ReleaseNotes(
        "4.5.0",
        NewsItem(Icons.Default.Palette, R.string.notes_4_5_0_palettes_title, R.string.notes_4_5_0_palettes_text),
        NewsItem(Icons.Default.SwapHoriz, R.string.notes_4_5_0_toolbar_title, R.string.notes_4_5_0_toolbar_text),
        NewsItem(Icons.AutoMirrored.Filled.Label, R.string.notes_4_5_0_labels_title, R.string.notes_4_5_0_labels_text),
        NewsItem(Icons.Default.PlayArrow, R.string.notes_4_5_0_video_title, R.string.notes_4_5_0_video_text),
        NewsItem(Icons.Default.AutoAwesome, R.string.notes_4_5_0_look_title, R.string.notes_4_5_0_look_text),
        updates = listOf(
            ReleaseNotes(
                "4.5.1",
                NewsItem(Icons.Default.Shuffle, R.string.notes_4_5_1_deck_title, R.string.notes_4_5_1_deck_text),
                NewsItem(Icons.AutoMirrored.Filled.RotateRight, R.string.notes_4_5_1_rotation_title, R.string.notes_4_5_1_rotation_text),
                NewsItem(Icons.Default.Fullscreen, R.string.notes_4_5_1_viewer_title, R.string.notes_4_5_1_viewer_text)
            )
        )
    ),
    ReleaseNotes(
        "4.4.0",
        NewsItem(Icons.Default.AutoAwesome, R.string.notes_4_4_0_look_title, R.string.notes_4_4_0_look_text),
        NewsItem(Icons.Default.BlurOn, R.string.notes_4_4_0_glass_title, R.string.notes_4_4_0_glass_text),
        NewsItem(Icons.Default.Info, R.string.notes_4_4_0_details_title, R.string.notes_4_4_0_details_text),
        NewsItem(Icons.Default.RawOn, R.string.notes_4_4_0_raw_title, R.string.notes_4_4_0_raw_text)
    ),
    ReleaseNotes(
        "4.3.0",
        NewsItem(Icons.AutoMirrored.Filled.Undo, R.string.notes_4_3_0_undo_title, R.string.notes_4_3_0_undo_text),
        NewsItem(Icons.Default.ViewCarousel, R.string.notes_4_3_0_timeline_title, R.string.notes_4_3_0_timeline_text),
        NewsItem(Icons.Default.AutoAwesome, R.string.notes_4_3_0_bestshot_title, R.string.notes_4_3_0_bestshot_text),
        NewsItem(Icons.AutoMirrored.Filled.RotateRight, R.string.notes_4_3_0_rotation_title, R.string.notes_4_3_0_rotation_text),
        updates = listOf(
            ReleaseNotes(
                "4.3.1",
                NewsItem(Icons.Default.Hd, R.string.notes_4_3_1_resolution_title, R.string.notes_4_3_1_resolution_text),
                NewsItem(Icons.Default.ZoomIn, R.string.notes_4_3_1_zoom_title, R.string.notes_4_3_1_zoom_text),
                NewsItem(Icons.Default.RestartAlt, R.string.notes_4_3_1_reset_title, R.string.notes_4_3_1_reset_text)
            )
        )
    ),
    ReleaseNotes(
        "4.2.0",
        NewsItem(Icons.Default.Lock, R.string.notes_4_2_0_keys_title, R.string.notes_4_2_0_keys_text),
        NewsItem(Icons.Default.GppMaybe, R.string.notes_4_2_0_http_title, R.string.notes_4_2_0_http_text),
        NewsItem(Icons.Default.CloudDone, R.string.notes_4_2_0_sync_title, R.string.notes_4_2_0_sync_text),
        NewsItem(Icons.Default.PhotoLibrary, R.string.notes_4_2_0_albums_title, R.string.notes_4_2_0_albums_text),
        NewsItem(Icons.Default.SettingsBackupRestore, R.string.notes_4_2_0_imports_title, R.string.notes_4_2_0_imports_text)
    ),
    ReleaseNotes(
        "4.1.0",
        NewsItem(Icons.Default.AutoAwesome, R.string.notes_4_1_0_bestshot_title, R.string.notes_4_1_0_bestshot_text),
        NewsItem(Icons.Default.ContentCopy, R.string.notes_4_1_0_duplicates_title, R.string.notes_4_1_0_duplicates_text),
        NewsItem(Icons.Default.Notifications, R.string.notes_4_1_0_reminder_title, R.string.notes_4_1_0_reminder_text),
        NewsItem(Icons.Default.Storage, R.string.notes_4_1_0_storage_title, R.string.notes_4_1_0_storage_text),
        updates = listOf(
            ReleaseNotes(
                "4.1.1",
                NewsItem(Icons.Default.School, R.string.notes_4_1_1_tutorial_title, R.string.notes_4_1_1_tutorial_text)
            )
        )
    ),
    ReleaseNotes(
        "4.0.0",
        NewsItem(Icons.Default.ContentCopy, R.string.notes_4_0_0_duplicates_title, R.string.notes_4_0_0_duplicates_text),
        NewsItem(Icons.Default.TouchApp, R.string.notes_4_0_0_doubletap_title, R.string.notes_4_0_0_doubletap_text),
        NewsItem(Icons.Default.Tune, R.string.notes_4_0_0_stacking_title, R.string.notes_4_0_0_stacking_text),
        NewsItem(Icons.Default.Palette, R.string.notes_4_0_0_login_title, R.string.notes_4_0_0_login_text),
        NewsItem(Icons.Default.CloudSync, R.string.notes_4_0_0_network_title, R.string.notes_4_0_0_network_text),
        updates = listOf(
            ReleaseNotes(
                "4.0.1",
                NewsItem(Icons.Default.Hd, R.string.notes_4_0_1_quality_title, R.string.notes_4_0_1_quality_text),
                NewsItem(Icons.Default.ScreenRotation, R.string.notes_4_0_1_landscape_title, R.string.notes_4_0_1_landscape_text),
                NewsItem(Icons.Default.BugReport, R.string.notes_4_0_1_fixes_title, R.string.notes_4_0_1_fixes_text)
            )
        )
    )
)
