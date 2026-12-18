package com.unitbv.myquiz.iam.service.impl;

import com.unitbv.myquiz.iam.entity.PermissionAction;
import com.unitbv.myquiz.iam.exception.ApiException;
import com.unitbv.myquiz.iam.repository.PermissionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PermissionServiceImplTest {

    @Mock
    private PermissionRepository permissionRepository;

    @InjectMocks
    private PermissionServiceImpl service;

    @Test
    void createPermissionRejectsKnownDuplicateNameAsConflict() {
        when(permissionRepository.existsByName("COURSE_READ")).thenReturn(true);

        ApiException exception = assertThrows(ApiException.class,
                () -> service.createPermission("COURSE_READ", "Read courses", "COURSE", PermissionAction.READ));

        assertEquals("CONFLICT", exception.getErrorCode().name());
        verify(permissionRepository, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void createPermissionRejectsBlankNameAsInvalidArgument() {
        ApiException exception = assertThrows(ApiException.class,
                () -> service.createPermission("", "Invalid permission", "COURSE", PermissionAction.READ));

        assertEquals("INVALID_ARGUMENT", exception.getErrorCode().name());
        verify(permissionRepository, never()).existsByName(org.mockito.ArgumentMatchers.anyString());
        verify(permissionRepository, never()).save(org.mockito.ArgumentMatchers.any());
    }
}
