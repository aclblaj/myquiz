package com.unitbv.myquiz.iam.controller;


import com.unitbv.myquiz.iam.dto.RegisterRequest;
import com.unitbv.myquiz.iam.dto.RegisterResponse;
import com.unitbv.myquiz.iam.dto.UserDTO;
import com.unitbv.myquiz.iam.dto.UserDetailsDTO;
import com.unitbv.myquiz.iam.entity.Permission;
import com.unitbv.myquiz.iam.entity.Role;
import com.unitbv.myquiz.iam.entity.User;
import com.unitbv.myquiz.iam.service.UsersService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;

import java.util.List;
import java.util.Optional;
import java.util.Set;

@RestController
@RequestMapping("api/users")
public class UsersController {
    private final UsersService usersService;

    public UsersController(UsersService usersService) {
        this.usersService = usersService;
    }

    @GetMapping("/test")
    public RegisterResponse test() {
        return new
                RegisterResponse(true, "yay", null);
    }


    @GetMapping
    public ResponseEntity<List<UserDTO>> getAllUsers() {
        List<UserDTO> users = usersService.getAllUsers().stream()
                .map(this::toUserDTO)
                .toList();
        return ResponseEntity.ok(users);
    }

    @GetMapping("/{userId}")
    public ResponseEntity<UserDTO> getUserById(@PathVariable Long userId) {
        Optional<User> user = usersService.getUserById(userId);
        return user.map(this::toUserDTO).map(ResponseEntity::ok)
                .orElseThrow(() -> new com.unitbv.myquiz.iam.exception.ResourceNotFoundException("User not found"));
    }

    @GetMapping("find/{identifier}")
    public ResponseEntity<UserDetailsDTO> findByIdentifier(@PathVariable String identifier) {
        User user = usersService.getByUsernameOrEmail(identifier)
                .orElseThrow(() -> new com.unitbv.myquiz.iam.exception.ResourceNotFoundException("User not found"));
        UserDetailsDTO userDetailsDTO = new UserDetailsDTO(
                user.getId(), user.getUsername(), user.getEmail(), user.getEnabled());
        return ResponseEntity.ok(userDetailsDTO);
    }

    @GetMapping("is-available/{username}")
    public ResponseEntity<Boolean> getUserByUsername(@PathVariable String username) {
        Optional<User> user = usersService.getUserByUsername(username);
        return ResponseEntity.ok(user.isEmpty());
    }

    @PostMapping("create")
    public ResponseEntity<RegisterResponse> createUser(@Valid @RequestBody RegisterRequest request) {
        User user = usersService.createUser(request.getUsername(), request.getEmail(), request.getPassword());
        UserDTO userDTO = toUserDTO(user);
        RegisterResponse response = new RegisterResponse(true, "User created successfully", userDTO);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * Assign role to user
     * @param userId User ID
     * @param roleId Role ID
     * @return Updated user
     */
    @PostMapping("/{userId}/roles/{roleId}")
    public ResponseEntity<UserDTO> assignRole(@PathVariable Long userId, @PathVariable Long roleId) {
        return ResponseEntity.ok(toUserDTO(usersService.assignRoleToUser(userId, roleId)));
    }

    /**
     * Remove role from user
     * @param userId User ID
     * @param roleId Role ID
     * @return Updated user
     */
    @DeleteMapping("/{userId}/roles/{roleId}")
    public ResponseEntity<UserDTO> removeRole(@PathVariable Long userId, @PathVariable Long roleId) {
        return ResponseEntity.ok(toUserDTO(usersService.removeRoleFromUser(userId, roleId)));
    }

    /**
     * Get all roles for a user
     * @param userId User ID
     * @return Set of roles
     */
    @GetMapping("/{userId}/roles")
    public ResponseEntity<Set<Role>> getUserRoles(@PathVariable Long userId) {
        return ResponseEntity.ok(usersService.getUserRoles(userId));
    }

    /**
     * Get all permissions for a user (merged from all roles)
     * @param userId User ID
     * @return Set of permissions
     */
    @GetMapping("/{userId}/permissions")
    public ResponseEntity<Set<Permission>> getUserPermissions(@PathVariable Long userId) {
        return ResponseEntity.ok(usersService.getUserPermissions(userId));
    }

    /**
     * Enable user account
     * @param userId User ID
     * @return Updated user
     */
    @PutMapping("/{userId}/enable")
    public ResponseEntity<UserDTO> enableUser(@PathVariable Long userId) {
        return ResponseEntity.ok(toUserDTO(usersService.enableUser(userId)));
    }

    /**
     * Disable user account
     * @param userId User ID
     * @return Updated user
     */
    @PutMapping("/{userId}/disable")
    public ResponseEntity<UserDTO> disableUser(@PathVariable Long userId) {
        return ResponseEntity.ok(toUserDTO(usersService.disableUser(userId)));
    }

    /**
     * Delete user account
     * @param userId User ID
     * @return No content
     */
    @DeleteMapping("/{userId}")
    public ResponseEntity<Void> deleteUser(@PathVariable Long userId) {
        usersService.deleteUser(userId);
        return ResponseEntity.noContent().build();
    }

    private UserDTO toUserDTO(User user) {
        return new UserDTO(user.getId(), user.getUsername(), user.getEmail(), user.getEnabled(),
                user.getCreatedAt(), user.getUpdatedAt());
    }

}
