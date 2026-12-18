package com.unitbv.myquiz.iam.service.impl;

import com.unitbv.myquiz.iam.entity.Permission;
import com.unitbv.myquiz.iam.entity.Role;
import com.unitbv.myquiz.iam.repository.PermissionRepository;
import com.unitbv.myquiz.iam.repository.RoleRepository;
import com.unitbv.myquiz.iam.service.RoleService;
import com.unitbv.myquiz.iam.exception.ResourceNotFoundException;
import com.unitbv.myquiz.iam.exceptions.ConflictException;
import com.unitbv.myquiz.iam.exceptions.InvalidRequestException;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Implementation of RoleService.
 */
@Service
public class RoleServiceImpl implements RoleService {

    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;

    public RoleServiceImpl(RoleRepository roleRepository, PermissionRepository permissionRepository) {
        this.roleRepository = roleRepository;
        this.permissionRepository = permissionRepository;
    }

    @Override
    public Role createRole(String name, String description) {
        validateName(name);
        if (name != null && roleRepository.existsByName(name)) {
            throw new ConflictException("Role name already exists");
        }
        Role role = new Role();
        role.setName(name);
        role.setDescription(description);
        role.setCreatedAt(OffsetDateTime.now());
        return roleRepository.save(role);
    }

    @Override
    public List<Role> getAllRoles() {
        return roleRepository.findAll();
    }

    @Override
    public Optional<Role> getRoleById(Long id) {
        return roleRepository.findById(id);
    }

    @Override
    public Optional<Role> getRoleByName(String name) {
        return roleRepository.findByName(name);
    }

    @Override
    public Role updateRole(Long id, String name, String description) {
        validateName(name);
        Optional<Role> optionalRole = roleRepository.findById(id);
        if (optionalRole.isPresent()) {
            Role role = optionalRole.get();
            if (name != null && !name.equals(role.getName()) && roleRepository.existsByName(name)) {
                throw new ConflictException("Role name already exists");
            }
            role.setName(name);
            role.setDescription(description);
            return roleRepository.save(role);
        }
        throw new ResourceNotFoundException("Role not found");
    }

    @Override
    public void deleteRole(Long id) {
        if (!roleRepository.existsById(id)) {
            throw new ResourceNotFoundException("Role not found");
        }
        roleRepository.deleteById(id);
    }

    @Override
    public Role addPermissionToRole(Long roleId, Long permissionId) {
        Role role = roleRepository.findById(roleId)
            .orElseThrow(() -> new ResourceNotFoundException("Role not found"));
        Permission permission = permissionRepository.findById(permissionId)
            .orElseThrow(() -> new ResourceNotFoundException("Permission not found"));

        role.getPermissions().add(permission);
        return roleRepository.save(role);
    }

    @Override
    public Role removePermissionFromRole(Long roleId, Long permissionId) {
        Role role = roleRepository.findById(roleId)
            .orElseThrow(() -> new ResourceNotFoundException("Role not found"));
        Permission permission = permissionRepository.findById(permissionId)
            .orElseThrow(() -> new ResourceNotFoundException("Permission not found"));

        role.getPermissions().remove(permission);
        return roleRepository.save(role);
    }

    @Override
    public Set<Permission> getRolePermissions(Long roleId) {
        Role role = roleRepository.findById(roleId)
            .orElseThrow(() -> new ResourceNotFoundException("Role not found"));
        return role.getPermissions();
    }

    private void validateName(String name) {
        if (name == null || name.isBlank() || name.length() > 50) {
            throw new InvalidRequestException("Role name is invalid");
        }
    }
}

