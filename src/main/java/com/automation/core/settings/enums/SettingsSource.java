package com.automation.core.settings.enums;

/** Where the payment settings in force come from. */
public enum SettingsSource {
    /** application.properties and the environment ({@code PaystackProperties}) */
    DEFAULT,
    /** saved by a super admin in the portal */
    PORTAL
}
