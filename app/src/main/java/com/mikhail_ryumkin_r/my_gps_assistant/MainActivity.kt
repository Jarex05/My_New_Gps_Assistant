package com.mikhail_ryumkin_r.my_gps_assistant

import android.annotation.SuppressLint
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.MenuItem
import android.view.ViewGroup
import android.view.Window
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.viewModels
import androidx.appcompat.app.ActionBarDrawerToggle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.GravityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.ViewGroupCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.drawerlayout.widget.DrawerLayout
import androidx.fragment.app.commit
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MyLocationService
import com.mikhail_ryumkin_r.my_gps_assistant.mainViewModels.MainViewModel
import com.google.android.material.navigation.NavigationView
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.ActivityMainBinding
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.BackgroundWorkGuideFragment
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.HomeFragment
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.SettingsFragment
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.RecordingARouteFragment
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.RoutesFragment
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.RouteCatalogFragment
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.brake.BrakingChetFragment
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.brake.BrakingNechetFragment
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.limitation.LimitationsChetFragment
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.limitation.LimitationsNechetFragment
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.pantograph.LoweringChetFragment
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.pantograph.LoweringNechetFragment
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.SetFragment
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.customField.CustomFieldChetFragment
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.customField.CustomFieldNechetFragment
import com.mikhail_ryumkin_r.my_gps_assistant.utils.SharedPref
import com.mikhail_ryumkin_r.my_gps_assistant.utils.openFragment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity(), NavigationView.OnNavigationItemSelectedListener {

    private lateinit var binding: ActivityMainBinding
    private val model: MainViewModel by viewModels {
        MainViewModel.ViewModelFactory((application as MainApp).database)
    }
    private var startupJob: Job? = null
    internal var isStartupReady = false
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(binding.root)
        // # Кодекс: системные панели и вырезы учитываем один раз для всего контейнера.
        ViewGroupCompat.installCompatInsetsDispatch(binding.drawerLayout)
        ViewCompat.setOnApplyWindowInsetsListener(binding.mainContent) { content, insets ->
            val safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            content.updatePadding(left = safe.left, top = safe.top, right = safe.right, bottom = safe.bottom)
            WindowInsetsCompat.CONSUMED
        }

        binding.drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED, GravityCompat.START)
        setSupportActionBar(binding.toolbar)

        val toggle = ActionBarDrawerToggle(this, binding.drawerLayout, binding.toolbar, R.string.nav_open, R.string.nav_close)
        binding.drawerLayout.addDrawerListener(toggle)
        toggle.syncState()

        binding.navigationDrawer.setNavigationItemSelectedListener(this)

        binding.bottomNavigation.background = null
        binding.bottomNavigation.setOnItemSelectedListener { item ->
            if (!isStartupReady) return@setOnItemSelectedListener false
            when(item.itemId) {
                R.id.bottom_home -> openFragment(HomeFragment.newInstance())
                R.id.bottom_route -> openFragment(RoutesFragment.newInstance())
            }
            true
        }

        binding.fab.setOnClickListener {
            if (isStartupReady) showBottomDialog()
        }
        binding.startupRetry.setOnClickListener { prepareStartup() }
        binding.startupContinue.setOnClickListener {
            if (startupJob?.isActive != true) openMainScreen()
        }
        prepareStartup()
    }

    // # Кодекс: блокируем управление до завершения подготовки, а при ошибке разрешаем повторить.
    private fun prepareStartup() {
        if (isStartupReady || startupJob?.isActive == true) return
        binding.startupProgress.isVisible = true
        binding.startupRetry.isVisible = false
        binding.startupContinue.isVisible = false
        binding.startupMessage.setText(R.string.startup_preparing)
        binding.startupDiagnostic.isVisible = false
        startupJob = lifecycleScope.launch {
            try {
                val app = application as MainApp
                app.prepareStartup()
                model.restoreNavigationTrack { MyLocationService.savedNavigationRouteId(app) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainActivity", "Не удалось подготовить базы данных", e)
                binding.startupProgress.isVisible = false
                binding.startupMessage.setText(
                    (e as? MainApp.StartupDatabaseException)?.messageRes ?: R.string.startup_failed
                )
                val cause = e.cause ?: e
                val detail = cause.message?.lineSequence()?.firstOrNull()?.take(160)
                binding.startupDiagnostic.text = getString(
                    R.string.startup_diagnostic, cause.javaClass.simpleName, detail.orEmpty()
                )
                binding.startupDiagnostic.isVisible = true
                binding.startupRetry.isVisible = true
                // # Кодекс: сбой предварительного открытия базы не запирает пользователя на экране подготовки.
                binding.startupContinue.isVisible = true
                return@launch
            }

            lifecycle.withResumed { openMainScreen() }
        }
    }

    private fun openMainScreen() {
        if (isStartupReady) return
        binding.startupContinue.isEnabled = false
        if (supportFragmentManager.findFragmentById(R.id.frame_layout) == null) {
            // # Кодекс: открываем первый экран один раз и снимаем блокировку после его подключения.
            supportFragmentManager.commit {
                replace(R.id.frame_layout, HomeFragment.newInstance())
                runOnCommit { showPreparedScreen() }
            }
        } else {
            showPreparedScreen()
        }
    }

    private fun showPreparedScreen() {
        isStartupReady = true
        binding.mainContent.isVisible = true
        ViewCompat.requestApplyInsets(binding.mainContent)
        binding.startupOverlay.isVisible = false
        binding.drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED, GravityCompat.START)
        (supportFragmentManager.findFragmentById(R.id.frame_layout) as? HomeFragment)?.onStartupReady()
    }

    override fun onNavigationItemSelected(item: MenuItem): Boolean {
        if (!isStartupReady) return false
        when(item.itemId) {
            R.id.recording_a_route -> openFragment(RecordingARouteFragment.newInstance())
            R.id.settings -> openFragment(SettingsFragment())
            R.id.background_work_guide -> openFragment(BackgroundWorkGuideFragment())
            R.id.route_catalog_menu -> openFragment(RouteCatalogFragment())
            R.id.setFragment -> openFragment(SetFragment())
        }
        binding.drawerLayout.closeDrawer(GravityCompat.START)
        return true
    }

    internal fun showRoutesForCatalogImport(asset: String) {
        if (model.routeImporter.rejectIfBusy(this)) return
        binding.bottomNavigation.menu.findItem(R.id.bottom_route).isChecked = true
        openFragment(RoutesFragment.newInstance(asset))
    }

    @Deprecated("Deprecated in Java")
    @SuppressLint("MissingSuperCall")
    override fun onBackPressed() {
        if (!isStartupReady) {
            finish()
            return
        }
        if (binding.drawerLayout.isDrawerOpen(GravityCompat.START)) {
            binding.drawerLayout.closeDrawer(GravityCompat.START)
        } else {
            super.onBackPressedDispatcher.onBackPressed()
        }
    }

    @SuppressLint("UseKtx")
    private fun showBottomDialog() {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.bottomsheetlayout)

        val v = SharedPref.getValue(applicationContext)

        if (v != 0) {
            //***************************************************************

            val limitationNechetLayout : TextView = dialog.findViewById(R.id.layoutLimitationNechet)
            val linearLayoutLimitationNechetLayout : LinearLayout = dialog.findViewById(R.id.linearLayoutLimitationNechet)
            linearLayoutLimitationNechetLayout.isGone = linearLayoutLimitationNechetLayout.isVisible

            limitationNechetLayout.setOnClickListener {
                dialog.dismiss()
                openFragment(LimitationsNechetFragment.newInstance())
            }

            //***************************************************************

            val loweringNechetLayout : TextView = dialog.findViewById(R.id.layoutLoweringNechet)
            val linearLayoutLoweringNechetLayout : LinearLayout = dialog.findViewById(R.id.linearLayoutLoweringNechet)
            linearLayoutLoweringNechetLayout.isGone = linearLayoutLoweringNechetLayout.isVisible

            loweringNechetLayout.setOnClickListener {
                dialog.dismiss()
                openFragment(LoweringNechetFragment.newInstance())
            }

            //***************************************************************

            val brakingNechetLayout : TextView = dialog.findViewById(R.id.layoutBrakingNechet)
            val linearLayoutBrakingNechetLayout : LinearLayout = dialog.findViewById(R.id.linearLayoutBrakingNechet)
            linearLayoutBrakingNechetLayout.isGone = linearLayoutBrakingNechetLayout.isVisible

            brakingNechetLayout.setOnClickListener {
                dialog.dismiss()
                openFragment(BrakingNechetFragment.newInstance())
            }

            //***************************************************************

//            var neutralInsertNechetLayout : TextView = dialog.findViewById(R.id.layoutNeutral_InsertNechet)
//            var linearLayoutNeutralInsertNechetLayout : LinearLayout = dialog.findViewById(R.id.linearLayoutNeutral_InsertNechet)
//            linearLayoutNeutralInsertNechetLayout.isGone = linearLayoutNeutralInsertNechetLayout.isVisible
//
//            neutralInsertNechetLayout.setOnClickListener {
//                dialog.dismiss()
//                openFragment(MainCustomNechetFragment.newInstance())
//            }

            //***************************************************************

            val customFieldNechetLayout : TextView = dialog.findViewById(R.id.layoutCustom_FieldNechet)
            val linearLayoutCustomFieldNechetLayout : LinearLayout = dialog.findViewById(R.id.linearLayoutCustom_FieldNechet)
            linearLayoutCustomFieldNechetLayout.isGone = linearLayoutCustomFieldNechetLayout.isVisible

            customFieldNechetLayout.setOnClickListener {
                dialog.dismiss()
                openFragment(CustomFieldNechetFragment.newInstance())
            }

            //***************************************************************
        } else {
            //***************************************************************

            val limitationChetLayout: TextView = dialog.findViewById(R.id.layoutLimitationChet)
            val linearLayoutLimitationChetLayout: LinearLayout =
                dialog.findViewById(R.id.linearLayoutLimitationChet)
            linearLayoutLimitationChetLayout.isGone = linearLayoutLimitationChetLayout.isVisible

            limitationChetLayout.setOnClickListener {
                dialog.dismiss()
                openFragment(LimitationsChetFragment.newInstance())
            }

            //***************************************************************

            val loweringChetLayout: TextView = dialog.findViewById(R.id.layoutLoweringChet)
            val linearLayoutLoweringChetLayout: LinearLayout =
                dialog.findViewById(R.id.linearLayoutLoweringChet)
            linearLayoutLoweringChetLayout.isGone = linearLayoutLoweringChetLayout.isVisible

            loweringChetLayout.setOnClickListener {
                dialog.dismiss()
                openFragment(LoweringChetFragment.newInstance())
            }

            //***************************************************************

            val brakingChetLayout: TextView = dialog.findViewById(R.id.layoutBrakingChet)
            val linearLayoutBrakingChetLayout: LinearLayout =
                dialog.findViewById(R.id.linearLayoutBrakingChet)
            linearLayoutBrakingChetLayout.isGone = linearLayoutBrakingChetLayout.isVisible

            brakingChetLayout.setOnClickListener {
                dialog.dismiss()
                openFragment(BrakingChetFragment.newInstance())
            }

            //***************************************************************

//            var neutralInsertChetLayout: TextView =
//                dialog.findViewById(R.id.layoutNeutral_InsertChet)
//            var linearLayoutNeutralInsertChetLayout: LinearLayout =
//                dialog.findViewById(R.id.linearLayoutNeutral_InsertChet)
//            linearLayoutNeutralInsertChetLayout.isGone =
//                linearLayoutNeutralInsertChetLayout.isVisible
//
//            neutralInsertChetLayout.setOnClickListener {
//                dialog.dismiss()
//                openFragment(MainCustomChetFragment.newInstance())
//            }

            //***************************************************************

            val customFieldChetLayout: TextView = dialog.findViewById(R.id.layoutCustom_FieldChet)
            val linearLayoutCustomFieldChetLayout: LinearLayout =
                dialog.findViewById(R.id.linearLayoutCustom_FieldChet)
            linearLayoutCustomFieldChetLayout.isGone = linearLayoutCustomFieldChetLayout.isVisible

            customFieldChetLayout.setOnClickListener {
                dialog.dismiss()
                openFragment(CustomFieldChetFragment.newInstance())
            }

            //***************************************************************
        }

            //***************************************************************

        val cancelButton : ImageView = dialog.findViewById(R.id.cancelButton)

        cancelButton.setOnClickListener {
            dialog.dismiss()
        }

        //***************************************************************

        dialog.show()
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.attributes?.windowAnimations = R.style.DialogAnimation
        dialog.window?.setGravity(Gravity.BOTTOM)


    }
}
