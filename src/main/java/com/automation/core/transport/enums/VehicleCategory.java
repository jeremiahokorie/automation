package com.automation.core.transport.enums;

/**
 * What a commercial vehicle is licensed to operate as. Stored by name; Hibernate puts a CHECK constraint on the
 * column that ddl-auto=update never widens, so a new value needs a migration that drops it (see V8).
 */
public enum VehicleCategory {
    TAXI,
    BUS,
    MINIBUS,
    TRICYCLE,
    MOTORCYCLE,
    TRUCK,
    TANKER,
    OTHER
}
