package com.tedri.assetmanager.yunzhijia;

import com.tedri.assetmanager.common.Result;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/yunzhijia")
public class YzjController {
    private final YzjSyncService syncService;

    public YzjController(YzjSyncService syncService) {
        this.syncService = syncService;
    }

    /** 手动同步云之家通讯录：只增量更新，不删除组织/人员。 */
    @PostMapping("/sync-contacts")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Map<String, Object>> syncContacts() {
        return Result.ok(syncService.sync());
    }
}
