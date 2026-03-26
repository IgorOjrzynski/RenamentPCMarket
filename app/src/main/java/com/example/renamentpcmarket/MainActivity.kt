package com.example.renamentpcmarket

import android.os.Bundle
import androidx.activity.addCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.view.GravityCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import com.example.renamentpcmarket.data.AppDatabase
import com.example.renamentpcmarket.data.InventoryRepository
import com.example.renamentpcmarket.databinding.ActivityMainBinding
import com.example.renamentpcmarket.ui.CatalogFragment
import com.example.renamentpcmarket.ui.DashboardFragment
import com.example.renamentpcmarket.ui.HistoryFragment
import com.example.renamentpcmarket.ui.ImportFragment
import com.example.renamentpcmarket.ui.ReportsFragment
import com.example.renamentpcmarket.ui.ScanFragment

enum class AppScreen(val menuId: Int, val title: String) {
    DASHBOARD(R.id.nav_dashboard, "Start"),
    IMPORT(R.id.nav_import, "Inwentaryzacja"),
    SCAN(R.id.nav_scan, "Liczenie"),
    CATALOG(R.id.nav_catalog, "Wyniki"),
    HISTORY(R.id.nav_history, "Historia liczeń"),
    REPORTS(R.id.nav_reports, "Raporty i eksport");

    companion object {
        fun fromMenuId(menuId: Int): AppScreen? = entries.firstOrNull { it.menuId == menuId }
    }
}

interface RefreshableScreen {
    fun refreshContent()
}

interface ScreenHost {
    val repository: InventoryRepository
    fun openScreen(screen: AppScreen)
    fun refreshCurrentScreen()
}

class MainActivity : AppCompatActivity(), ScreenHost {

    private lateinit var binding: ActivityMainBinding
    private lateinit var repositoryInternal: InventoryRepository
    private var currentScreen = AppScreen.DASHBOARD

    override val repository: InventoryRepository
        get() = repositoryInternal

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val db = AppDatabase.create(this)
        repositoryInternal = InventoryRepository(db)

        setSupportActionBar(binding.toolbar)
        binding.toolbar.inflateMenu(R.menu.main_toolbar_menu)
        binding.toolbar.setNavigationOnClickListener { handleToolbarNavigation() }
        binding.toolbar.setOnMenuItemClickListener(::handleToolbarAction)

        binding.navigationView.setNavigationItemSelectedListener { item ->
            val screen = AppScreen.fromMenuId(item.itemId) ?: return@setNavigationItemSelectedListener false
            openScreen(screen)
            binding.drawerLayout.closeDrawer(GravityCompat.START)
            true
        }

        supportFragmentManager.addOnBackStackChangedListener {
            syncCurrentScreenWithFragment()
        }

        currentScreen = savedInstanceState
            ?.getString(KEY_SCREEN)
            ?.let { runCatching { AppScreen.valueOf(it) }.getOrNull() }
            ?: AppScreen.DASHBOARD

        if (savedInstanceState == null) {
            showRootScreen(currentScreen)
        } else {
            syncCurrentScreenWithFragment(currentScreen)
        }

        onBackPressedDispatcher.addCallback(this) {
            if (!navigateBack()) finish()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_SCREEN, currentScreen.name)
    }

    override fun openScreen(screen: AppScreen) {
        when {
            screen == currentScreen -> Unit
            screen == AppScreen.DASHBOARD -> showRootScreen(screen)
            else -> showScreen(screen, addToBackStack = true)
        }
    }

    override fun refreshCurrentScreen() {
        (supportFragmentManager.findFragmentById(R.id.fragmentContainer) as? RefreshableScreen)?.refreshContent()
    }

    private fun showRootScreen(screen: AppScreen) {
        supportFragmentManager.popBackStackImmediate(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
        val restoredScreen = currentFragmentScreen()
        if (restoredScreen == screen && supportFragmentManager.findFragmentById(R.id.fragmentContainer) != null) {
            currentScreen = screen
            updateChrome(screen)
            return
        }
        showScreen(screen, addToBackStack = false)
    }

    private fun showScreen(screen: AppScreen, addToBackStack: Boolean) {
        currentScreen = screen
        updateChrome(screen)
        supportFragmentManager.beginTransaction()
            .setReorderingAllowed(true)
            .replace(R.id.fragmentContainer, fragmentFor(screen), screen.name)
            .apply {
                if (addToBackStack) {
                    addToBackStack(screen.name)
                }
            }
            .commit()
    }

    private fun updateChrome(screen: AppScreen) {
        supportActionBar?.title = screen.title
        binding.navigationView.setCheckedItem(screen.menuId)
        binding.toolbar.navigationIcon = AppCompatResources.getDrawable(
            this,
            if (screen == AppScreen.DASHBOARD) {
                android.R.drawable.ic_menu_sort_by_size
            } else {
                androidx.appcompat.R.drawable.abc_ic_ab_back_material
            }
        )
        binding.toolbar.menu.findItem(R.id.action_dashboard)?.isVisible = screen != AppScreen.DASHBOARD
        binding.toolbar.menu.findItem(R.id.action_screens)?.isVisible = screen != AppScreen.DASHBOARD
    }

    private fun fragmentFor(screen: AppScreen): Fragment =
        when (screen) {
            AppScreen.DASHBOARD -> DashboardFragment()
            AppScreen.IMPORT -> ImportFragment()
            AppScreen.SCAN -> ScanFragment()
            AppScreen.CATALOG -> CatalogFragment()
            AppScreen.HISTORY -> HistoryFragment()
            AppScreen.REPORTS -> ReportsFragment()
        }

    private fun handleToolbarNavigation() {
        if (currentScreen == AppScreen.DASHBOARD) {
            binding.drawerLayout.openDrawer(GravityCompat.START)
        } else {
            navigateBack()
        }
    }

    private fun handleToolbarAction(item: android.view.MenuItem): Boolean =
        when (item.itemId) {
            R.id.action_dashboard -> {
                openScreen(AppScreen.DASHBOARD)
                true
            }

            R.id.action_screens -> {
                binding.drawerLayout.openDrawer(GravityCompat.START)
                true
            }

            else -> false
        }

    private fun navigateBack(): Boolean =
        when {
            binding.drawerLayout.isDrawerOpen(GravityCompat.START) -> {
                binding.drawerLayout.closeDrawer(GravityCompat.START)
                true
            }

            supportFragmentManager.backStackEntryCount > 0 -> {
                supportFragmentManager.popBackStack()
                true
            }

            currentScreen != AppScreen.DASHBOARD -> {
                showRootScreen(AppScreen.DASHBOARD)
                true
            }

            else -> false
        }

    private fun syncCurrentScreenWithFragment(fallback: AppScreen = currentScreen) {
        currentScreen = currentFragmentScreen() ?: fallback
        updateChrome(currentScreen)
    }

    private fun currentFragmentScreen(): AppScreen? {
        val fragment = supportFragmentManager.findFragmentById(R.id.fragmentContainer) ?: return null
        fragment.tag?.let { tag ->
            runCatching { AppScreen.valueOf(tag) }.getOrNull()?.let { return it }
        }
        return when (fragment) {
            is DashboardFragment -> AppScreen.DASHBOARD
            is ImportFragment -> AppScreen.IMPORT
            is ScanFragment -> AppScreen.SCAN
            is CatalogFragment -> AppScreen.CATALOG
            is HistoryFragment -> AppScreen.HISTORY
            is ReportsFragment -> AppScreen.REPORTS
            else -> null
        }
    }

    companion object {
        private const val KEY_SCREEN = "current_screen"
    }
}
