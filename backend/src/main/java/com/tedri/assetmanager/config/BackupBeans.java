package com.tedri.assetmanager.config;

import com.tedri.assetmanager.mapper.*;
import com.tedri.assetmanager.service.BackupService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

@Configuration
public class BackupBeans {
    @Bean
    public List<BackupService.TableSnapshot> tableSnapshots(
            OrganizationMapper organizationMapper, AssetCategoryMapper assetCategoryMapper,
            SupplierMapper supplierMapper, AssetStatusMapper assetStatusMapper, PersonMapper personMapper,
            AssetMapper assetMapper, AssetTransactionMapper assetTransactionMapper,
            AssetRepairMapper assetRepairMapper, ScrapApplicationMapper scrapApplicationMapper,
            ToolExchangeMapper toolExchangeMapper, StockCategoryMapper stockCategoryMapper,
            StockItemMapper stockItemMapper, StockRecordMapper stockRecordMapper,
            DepreciationRecordMapper depreciationRecordMapper, AssetCodeRuleMapper assetCodeRuleMapper,
            SysUserMapper sysUserMapper, SysRoleMapper sysRoleMapper, SystemLogMapper systemLogMapper,
            SystemConfigMapper systemConfigMapper, SystemSettingMapper systemSettingMapper) {
        return Arrays.asList(
                snapshot("organization", () -> organizationMapper.selectList(null)),
                snapshot("asset_category", () -> assetCategoryMapper.selectList(null)),
                snapshot("supplier", () -> supplierMapper.selectList(null)),
                snapshot("asset_status", () -> assetStatusMapper.selectList(null)),
                snapshot("person", () -> personMapper.selectList(null)),
                snapshot("asset", () -> assetMapper.selectList(null)),
                snapshot("asset_transaction", () -> assetTransactionMapper.selectList(null)),
                snapshot("asset_repair", () -> assetRepairMapper.selectList(null)),
                snapshot("scrap_application", () -> scrapApplicationMapper.selectList(null)),
                snapshot("tool_exchange", () -> toolExchangeMapper.selectList(null)),
                snapshot("stock_category", () -> stockCategoryMapper.selectList(null)),
                snapshot("stock_item", () -> stockItemMapper.selectList(null)),
                snapshot("stock_record", () -> stockRecordMapper.selectList(null)),
                snapshot("depreciation_record", () -> depreciationRecordMapper.selectList(null)),
                snapshot("asset_code_rule", () -> assetCodeRuleMapper.selectList(null)),
                snapshot("sys_user", () -> sysUserMapper.selectList(null)),
                snapshot("sys_role", () -> sysRoleMapper.selectList(null)),
                snapshot("system_log", () -> systemLogMapper.selectList(null)),
                snapshot("system_config", () -> systemConfigMapper.selectList(null)),
                snapshot("system_setting", () -> systemSettingMapper.selectList(null))
        );
    }

    private static BackupService.TableSnapshot snapshot(String name, Supplier<List<?>> rows) {
        return new BackupService.TableSnapshot() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public List<?> rows() {
                return rows.get();
            }
        };
    }
}
