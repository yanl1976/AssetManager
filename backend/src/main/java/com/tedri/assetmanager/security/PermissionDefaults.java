package com.tedri.assetmanager.security;

import java.util.List;

public final class PermissionDefaults {
    private PermissionDefaults() {
    }

    public static List<String> forRole(String role) {
        if (role == null) return List.of();
        return switch (role) {
            case "device_manager" -> List.of(
                    "asset_add", "asset_edit", "assets_export", "assets_import",
                    "asset_borrow", "asset_return", "asset_scrap", "scrap_list",
                    "tool_exchange", "repair_list", "basic_edit");
            case "stock_manager" -> List.of("stock_in", "stock_out", "stock_view", "basic_edit");
            default -> List.of();
        };
    }
}
