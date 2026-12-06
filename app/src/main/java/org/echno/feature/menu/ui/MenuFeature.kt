package org.echno.feature.menu.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import org.echno.R

/** A group of rows in the Menu, under its label, in the order the Menu shows them. */
enum class MenuGroup(@param:StringRes val labelRes: Int) {
    Workspace(R.string.menu_section_workspace),
    Reporting(R.string.menu_section_reporting),
    MyEchno(R.string.menu_section_my_echno),
    Settings(R.string.menu_section_settings)
}

/** The colour of a row's icon tile. It only sets rows apart; the words say what each one does. */
enum class MenuTone { Info, Navy, Warning, Success, Violet, Danger }

/**
 * A place in the Menu that isn't built yet. Its row opens a "Coming soon" page with its name and
 * description; when the feature lands, remove it from here and give its row the real screen.
 * Rows show in declaration order within their [group]; [Settings] has no group, it is the gear at
 * the top of the Menu.
 */
enum class MenuFeature(
    @param:StringRes val titleRes: Int,
    @param:StringRes val descriptionRes: Int,
    @param:DrawableRes val iconRes: Int,
    val tone: MenuTone,
    val group: MenuGroup?
) {
    People(R.string.menu_people, R.string.menu_people_description, R.drawable.ic_people, MenuTone.Info, MenuGroup.Workspace),
    Assets(R.string.menu_assets, R.string.menu_assets_description, R.drawable.ic_assets, MenuTone.Warning, MenuGroup.Workspace),
    Materials(R.string.menu_materials, R.string.menu_materials_description, R.drawable.ic_materials, MenuTone.Info, MenuGroup.Workspace),
    Procurement(
        R.string.menu_procurement,
        R.string.menu_procurement_description,
        R.drawable.ic_procurement,
        MenuTone.Success,
        MenuGroup.Workspace
    ),
    Inspections(
        R.string.menu_inspections,
        R.string.menu_inspections_description,
        R.drawable.ic_inspections,
        MenuTone.Violet,
        MenuGroup.Workspace
    ),
    Documents(R.string.menu_documents, R.string.menu_documents_description, R.drawable.ic_documents, MenuTone.Violet, MenuGroup.Workspace),
    Compliance(
        R.string.menu_compliance,
        R.string.menu_compliance_description,
        R.drawable.ic_compliance,
        MenuTone.Warning,
        MenuGroup.Workspace
    ),
    Finance(R.string.menu_finance, R.string.menu_finance_description, R.drawable.ic_finance, MenuTone.Success, MenuGroup.Workspace),

    Reports(R.string.menu_reports, R.string.menu_reports_description, R.drawable.ic_reports, MenuTone.Info, MenuGroup.Reporting),
    Approvals(R.string.menu_approvals, R.string.menu_approvals_description, R.drawable.ic_approvals, MenuTone.Success, MenuGroup.Reporting),

    Tasks(R.string.menu_tasks, R.string.menu_tasks_description, R.drawable.ic_tasks, MenuTone.Success, MenuGroup.MyEchno),
    Saved(R.string.menu_saved, R.string.menu_saved_description, R.drawable.ic_saved, MenuTone.Warning, MenuGroup.MyEchno),
    Offline(R.string.menu_offline, R.string.menu_offline_description, R.drawable.ic_sync, MenuTone.Info, MenuGroup.MyEchno),

    NotificationSettings(
        R.string.menu_notification_settings,
        R.string.menu_notification_settings_description,
        R.drawable.ic_notifications,
        MenuTone.Warning,
        MenuGroup.Settings
    ),
    Security(R.string.menu_security, R.string.menu_security_description, R.drawable.ic_lock, MenuTone.Navy, MenuGroup.Settings),
    CompanySettings(
        R.string.menu_company_settings,
        R.string.menu_company_settings_description,
        R.drawable.ic_organization,
        MenuTone.Info,
        MenuGroup.Settings
    ),
    Help(R.string.menu_help, R.string.menu_help_description, R.drawable.ic_help, MenuTone.Info, MenuGroup.Settings),
    About(R.string.menu_about, R.string.menu_about_description, R.drawable.ic_info, MenuTone.Info, MenuGroup.Settings),

    Settings(R.string.menu_settings, R.string.menu_settings_description, R.drawable.ic_settings, MenuTone.Navy, group = null);

    companion object {
        /** The not-yet-built places in [group], in the order they show. */
        fun inGroup(group: MenuGroup): List<MenuFeature> = entries.filter { it.group == group }
    }
}
