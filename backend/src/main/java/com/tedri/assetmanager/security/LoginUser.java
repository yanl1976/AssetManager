package com.tedri.assetmanager.security;

import lombok.Data;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Data
public class LoginUser implements UserDetails {
    private Long userId;
    private Long legacyId;
    private Long orgId;
    private String username;
    private String password;
    private String name;
    private String role;
    private String status;
    private List<Long> orgIds = Collections.emptyList();
    private List<Long> categoryIds = Collections.emptyList();
    private List<Long> stockCategoryIds = Collections.emptyList();
    private List<String> permissions = Collections.emptyList();

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        if ("admin".equals(role)) {
            return List.of(new SimpleGrantedAuthority("ROLE_ADMIN"));
        }
        List<String> effective = permissions == null || permissions.isEmpty()
                ? PermissionDefaults.forRole(role)
                : permissions;
        List<GrantedAuthority> authorities = effective.stream()
                .map(p -> new SimpleGrantedAuthority("PERM_" + p))
                .collect(Collectors.toList());
        authorities.add(new SimpleGrantedAuthority("ROLE_" + role.toUpperCase()));
        return authorities;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return "active".equals(status);
    }
}
