package com.github.miwu.ui.main.adapter

import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentPagerAdapter
import com.github.miwu.R
import com.github.miwu.domain.model.MainPage
import com.github.miwu.ui.main.fragment.DeviceFragment
import com.github.miwu.ui.main.fragment.MiWuFragment
import com.github.miwu.ui.main.fragment.RoomFragment
import com.github.miwu.ui.main.fragment.SceneFragment
import com.github.miwu.ui.main.fragment.UserFragment

@get:StringRes
internal val MainPage.titleRes: Int
    get() = when (this) {
        MainPage.FAVORITES -> R.string.app_name
        MainPage.DEVICES -> R.string.device
        MainPage.SCENES -> R.string.scene
        MainPage.ROOMS -> R.string.room
        MainPage.MORE -> R.string.more
    }

@Suppress("DEPRECATION")
class MainViewPagerAdapter(
    activity: AppCompatActivity,
    val pages: List<MainPage>,
) : FragmentPagerAdapter(activity.supportFragmentManager, BEHAVIOR_RESUME_ONLY_CURRENT_FRAGMENT) {
    override fun getCount() = pages.size

    override fun getItemId(position: Int) = pages[position].id

    override fun getItem(position: Int): Fragment = when (pages[position]) {
        MainPage.FAVORITES -> MiWuFragment()
        MainPage.DEVICES -> DeviceFragment()
        MainPage.SCENES -> SceneFragment()
        MainPage.ROOMS -> RoomFragment()
        MainPage.MORE -> UserFragment()
    }
}
