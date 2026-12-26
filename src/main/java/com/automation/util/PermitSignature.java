package com.automation.util;

/**
 * What the signature block of a permit prints for its authority: the signature image (PNG or JPEG, or null), the
 * signatory's name (or null) and the title under it.
 */
public record PermitSignature(String title, String name, byte[] image) {
}
