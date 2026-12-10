package com.ecommerce.project.entity;

import com.ecommerce.project.entity.enumerated.Permission;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "roles")
public class Role {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "role_id")
    private Long roleId;

    /** e.g. ROLE_USER, ROLE_ADMIN (see RoleApp for the built-in ones). */
    @Column(name = "role_name", length = 30, nullable = false, unique = true)
    private String roleName;

    private String description;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "role_permissions", joinColumns = @JoinColumn(name = "role_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "permission", length = 60, nullable = false)
    private Set<Permission> permissions = new HashSet<>();

    public Role(String roleName, String description) {
        this.roleName = roleName;
        this.description = description;
    }

    public boolean hasAllPermissions() {
        return permissions.containsAll(EnumSet.allOf(Permission.class));
    }
}
