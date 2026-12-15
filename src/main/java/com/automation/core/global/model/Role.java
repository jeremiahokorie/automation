package com.automation.core.global.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "roles")
public class Role {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private String value;
    private String description;

    @ManyToMany(mappedBy = "roles")
    private List<User> users;

    @ManyToMany(fetch = FetchType.EAGER)
    private List<Permission> permissions;

    public List<String>getAuthorities(){
        List<String> authorities = new ArrayList<>();
        authorities.add("ROLE_" + value);
        authorities.addAll(permissionValues());
        return authorities;
    }

    public List<String> permissionValues() {
        return permissions == null ? List.of()
                : permissions.stream().map(Permission::getValue).filter(Objects::nonNull).distinct().toList();
    }
}
