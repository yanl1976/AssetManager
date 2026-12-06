package com.tedri.assetmanager.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tedri.assetmanager.entity.SysRole;
import com.tedri.assetmanager.entity.SysUser;
import com.tedri.assetmanager.mapper.SysRoleMapper;
import com.tedri.assetmanager.mapper.SysUserMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class DataInitializer implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);
    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final PasswordEncoder passwordEncoder;
    private final AppProperties properties;

    public DataInitializer(SysUserMapper userMapper, SysRoleMapper roleMapper,
                           PasswordEncoder passwordEncoder, AppProperties properties) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (roleMapper.selectCount(new LambdaQueryWrapper<SysRole>().eq(SysRole::getName, "admin")) == 0) {
            SysRole role = new SysRole();
            role.setName("admin");
            role.setDescription("系统管理员");
            role.setPermissions("*");
            roleMapper.insert(role);
        }
        if (userMapper.selectCount(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, "admin")) > 0) {
            return;
        }
        if (properties.getAdminPassword() == null || properties.getAdminPassword().isBlank()) {
            throw new IllegalStateException("ASSET_ADMIN_PASSWORD is required when no admin user exists");
        }
        SysUser admin = new SysUser();
        admin.setUsername("admin");
        admin.setName("管理员");
        admin.setPassword(passwordEncoder.encode(properties.getAdminPassword()));
        admin.setOrgId(1L);
        admin.setRole("admin");
        admin.setStatus("active");
        userMapper.insert(admin);
        log.info("admin user initialized; default password must be changed before production use");
    }
}
