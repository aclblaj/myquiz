package com.unitbv.myquiz.iam.service.impl;

import com.unitbv.myquiz.iam.entity.Permission;
import com.unitbv.myquiz.iam.entity.Role;
import com.unitbv.myquiz.iam.exception.ApiException;
import com.unitbv.myquiz.iam.repository.PermissionRepository;
import com.unitbv.myquiz.iam.repository.RoleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RoleServiceImplTest {

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private PermissionRepository permissionRepository;

    @InjectMocks
    private RoleServiceImpl service;

    @Test
    void createRoleRejectsKnownDuplicateNameAsConflict() {
        when(roleRepository.existsByName("ADMIN")).thenReturn(true);

        ApiException exception = assertThrows(ApiException.class,
                () -> service.createRole("ADMIN", "Administrator"));

        assertEquals("CONFLICT", exception.getErrorCode().name());
        verify(roleRepository, never()).save(org.mockito.ArgumentMatchers.any(Role.class));
    }

    @Test
    void updateRoleRejectsKnownDuplicateNameAsConflict() {
        Role current = new Role();
        current.setName("USER");
        when(roleRepository.findById(7L)).thenReturn(Optional.of(current));
        when(roleRepository.existsByName("ADMIN")).thenReturn(true);

        ApiException exception = assertThrows(ApiException.class,
                () -> service.updateRole(7L, "ADMIN", "Administrator"));

        assertEquals("CONFLICT", exception.getErrorCode().name());
        verify(roleRepository, never()).save(org.mockito.ArgumentMatchers.any(Role.class));
    }

    @Test
    void updateRoleAllowsKeepingItsCurrentUniqueName() {
        Role current = new Role();
        current.setName("USER");
        when(roleRepository.findById(7L)).thenReturn(Optional.of(current));
        when(roleRepository.save(current)).thenReturn(current);

        Role updated = service.updateRole(7L, "USER", "Updated description");

        assertEquals(current, updated);
        verify(roleRepository, never()).existsByName("USER");
    }

    @Test
    void createRoleRejectsBlankNameAsInvalidArgument() {
        ApiException exception = assertThrows(ApiException.class,
                () -> service.createRole("  ", "Invalid role"));

        assertEquals("INVALID_ARGUMENT", exception.getErrorCode().name());
        verify(roleRepository, never()).existsByName(org.mockito.ArgumentMatchers.anyString());
        verify(roleRepository, never()).save(org.mockito.ArgumentMatchers.any(Role.class));
    }
}
