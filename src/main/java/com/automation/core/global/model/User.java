package com.automation.core.global.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.annotations.ApiParam;
import jakarta.persistence.*;
import com.automation.core.lga.model.Ward;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@SuperBuilder
@Data
@AllArgsConstructor
@NoArgsConstructor
@Entity
@Table(name = "user")
public class User implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long Id;
    @Column(name = "firstName")
    private String firstName;
    @Column(name = "lastName")
    private String lastName;
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @Column(name = "password")
    private String password;
    @Column(name = "email")
    private String email;
    @Column(name = "createDate")
    private LocalDate createDate;
    @Column(name = "phone_number")
    private String phoneNumber;
    @Column(name = "address")
    private String address;
    @Column(name = "street")
    private String street;
    @Column(name = "city")
    private String city;
    private String state;
    private String zip;
    @Column(name = "nin")
    private String nin;
    @Column(name = "absin")
    private String absin;
    @Column(name = "status")
    private String status;
    @Column(name = "reset_token")
    private String resetToken;
    @Column(name = "reset_token_expiry_datetime")
    private LocalDateTime resetTokenExpiryDateTime;


    @Column(name = "last_login_date")
    private Date lastLoginDate;

    @Column(name = "last_login_ip")
    private String lastLoginIp;

    @Column(name = "user_lock")
    private Integer userLock;

    @Column(name = "user_lock_date")
    private Date userLockDate;

    @Column(name = "last_password_reset_date")
    private Date lastPasswordResetDate;
    private Boolean isPayed = false;

    /** True until someone given a default password replaces it. Null on accounts created before this existed. */
    @JsonIgnore
    private Boolean mustChangePassword;

    private LocalDateTime createdAt;

    @Builder.Default
    @JsonIgnore
    @ApiParam(value = "Page number. This is to support multi paged response", example = "1")
    private Integer page = 1;

    @ApiParam(value = "Page size of returned records. Number of records to be returned on a page.", example = "10")
    @JsonIgnore
    @Builder.Default
    private Integer size = 25;

    @ManyToMany(fetch = FetchType.EAGER)
    private List<Role> roles;

    @ManyToOne
    private Role role;

    @ManyToMany(fetch = FetchType.EAGER)
    private List<Permission> permissions;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ward_id")
    private Ward ward;


    public List<? extends GrantedAuthority> getAuthorities() {
        return roles.stream().flatMap(r -> r.getAuthorities().stream())
                .map(SimpleGrantedAuthority::new).collect(Collectors.toList());
    }

    /** What this user may do. Permissions belong to roles; the permissions column is an unused copy. */
    public List<String> permissionValues() {
        return roles == null ? List.of()
                : roles.stream().flatMap(role -> role.permissionValues().stream()).distinct().sorted().toList();
    }

    /**
     * The values of the roles shown for this user (e.g. USER), each once. The join table has no unique key, so a
     * role can be stored twice for a user; it must still show once. A global admin is already a super admin, so a
     * SUPERADMIN role they also hold is not shown. This is display only: authorities come from
     * CustomUserDetailsService.
     */
    public List<String> roleValues() {
        return shownRoles().map(Role::getValue).filter(Objects::nonNull).distinct().toList();
    }

    /** The display names of the roles shown for this user (see {@link #roleValues()}), each once, joined with ", ". */
    public String roleNames() {
        return shownRoles().map(Role::getName).filter(Objects::nonNull).distinct().collect(Collectors.joining(", "));
    }

    private java.util.stream.Stream<Role> shownRoles() {
        if (roles == null) return java.util.stream.Stream.empty();
        boolean globalAdmin = roles.stream().anyMatch(role -> "GLOBALADMIN".equals(role.getValue()));
        return roles.stream().filter(role -> !(globalAdmin && "SUPERADMIN".equals(role.getValue())));
    }

    public boolean hasDefaultPassword() {
        return Boolean.TRUE.equals(mustChangePassword);
    }

    @PrePersist
    public void prePersist() {
        createdAt = LocalDateTime.now();
    }

}
