package com.automation.core.global.service.ServiceImpl;

import com.automation.core.global.dto.request.ChangePasswordRequest;
import com.automation.core.global.dto.request.UserAdminRequest;
import com.automation.core.global.dto.request.UserRequest;
import com.automation.core.global.dto.response.AdminUserResponse;
import com.automation.core.global.dto.response.UserResponse;
import com.automation.core.global.exception.ApiException;
import com.automation.core.global.exception.DuplicateResourceException;
import com.automation.core.global.exception.GlobalException;
import com.automation.core.global.exception.ResourceNotFoundException;
import com.automation.core.global.model.Permission;
import com.automation.core.global.model.Role;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.PermissionRepository;
import com.automation.core.global.repository.RoleRepository;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.global.service.UserService.UserService;
import com.automation.core.lga.model.LocalGovernment;
import com.automation.core.lga.model.Ward;
import com.automation.core.lga.repository.LocalGovernmentRepository;
import com.automation.core.lga.repository.WardRepository;
import com.automation.events.EmailNotificationEvent;
import com.automation.util.SecurityUtils;
import com.automation.util.jwt.JwtUtil;
//import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableMap;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Slf4j
@RequiredArgsConstructor
@Service
public class UserServiceImpl implements UserService {

    private static final String CITIZEN_ROLE = "USER";
    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final String WARD_LEADER_ROLE = "WARD_LEADER";
    private static final Set<String> WARD_SCOPED_ROLES = Set.of(WARD_LEADER_ROLE, "REPRESENTATIVE");

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher publisher;
    private final PermissionRepository permissionRepository;
    private final JwtUtil jwtUtil;
    private final LocalGovernmentRepository localGovernmentRepository;
    private final WardRepository wardRepository;

    @Override
    public UserResponse createUser(UserRequest userRequest) {
        String email = userRequest.getEmail() == null ? "" : userRequest.getEmail().trim();
        if (!email.matches("[^@\\s]+@[^@\\s]+")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter a valid email address");
        }

        if (userRequest.getPassword() == null || userRequest.getPassword().length() < MIN_PASSWORD_LENGTH) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The password needs at least " + MIN_PASSWORD_LENGTH + " characters");
        }
        requireUnusedEmail(email);
        // Anyone who registers themselves is a citizen; only a super admin can give other roles
        Role userRole = roleRepository.findFirstByValueOrderByIdAsc(CITIZEN_ROLE).orElseThrow(() -> new GlobalException("Default role not found"));
        User createUser = new User();
        createUser.setEmail(email);
        createUser.setFirstName(userRequest.getFirstName());
        createUser.setLastName(userRequest.getLastName());
        createUser.setPassword(passwordEncoder.encode(userRequest.getPassword()));
        createUser.setPhoneNumber(userRequest.getPhoneNumber());
        createUser.setAddress(userRequest.getAddress());
        createUser.setRole(userRole);
        createUser.setRoles(new ArrayList<>(List.of(userRole)));
        createUser.setNin(userRequest.getNin());
        createUser.setCity(userRequest.getCity());
        createUser.setZip(userRequest.getZip());
        createUser.setState("Abia State");
        createUser.setStreet(userRequest.getStreet());
        createUser.setWard(resolveWardForRequest(userRequest.getLocalGovernmentId(), userRequest.getWardId()));
        createUser.setCreateDate(LocalDate.now());
        userRepository.save(createUser);
        publisher.publishEvent(new EmailNotificationEvent(this, "welcome", ImmutableMap.of("recipient", createUser.getEmail(), "name", createUser.getFirstName() + "  " + createUser.getLastName())));
        return withPermissions(createUser);
    }

    @Override
    public UserResponse getProfile(String email) {
        return withPermissions(loadUserByUsername(email));
    }

    private UserResponse withPermissions(User user) {
        UserResponse response = toResponse(user);
        response.setPermissions(user.permissionValues());
        return response;
    }

    public Page<UserResponse> getAllUsers(int page, int size, String sortBy, String sortDir) {
        Sort sort = sortDir.equalsIgnoreCase(Sort.Direction.ASC.name())
                ? Sort.by(sortBy).ascending()
                : Sort.by(sortBy).descending();
        PageRequest pageRequest = PageRequest.of(page, size, sort);
        return userRepository.findAll(pageRequest).map(this::toResponse);
    }

    @Override
    public Page<UserResponse> getPaginatedUsers(int offset, int pageSize) {
        Page<User> usersPage = userRepository.findAll(
                PageRequest.of(offset, pageSize, Sort.by(Sort.Direction.DESC, "id"))
        );
        return usersPage.map(this::toResponse);
    }


    @Override
    public List<UserResponse> getUsers() {
        return userRepository.findAllByOrderByCreatedAtDesc().stream().map(this::toResponse).toList();
    }

    @Override
    public UserResponse deleteById(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));
        if (isCurrentUser(user)) {
            throw new ApiException(HttpStatus.CONFLICT, "You cannot delete your own account");
        }
        requireGlobalAdminForTopUser(user);
        try {
            userRepository.delete(user);
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT, "This user has applications or other records and cannot be deleted");
        }
        return new UserResponse("Deleted user with ID: " + id);
    }

    @Override
    public User findByAbsin(String absin) {
        return userRepository.findByAbsin(absin)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ABSIN: " + absin));
    }

    @Override
    public User loadUserByUsername(String email) throws UsernameNotFoundException {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found with email: " + email));
    }

    @Override
    public UserResponse updateUser(Long userId, UserRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + userId));
        if (!isCurrentUser(user) && !SecurityUtils.isSuperAdmin()) {
            throw new AccessDeniedException("You can only update your own profile");
        }
        if (!isCurrentUser(user)) {
            // Changing a top admin's email would let a super admin take over the account through a password reset
            requireGlobalAdminForTopUser(user);
        }
        // Checked before anything changes, so a refused request leaves the profile as it was
        Ward newWard = hasWard(request.getLocalGovernmentId(), request.getWardId())
                ? resolveWardForRequest(request.getLocalGovernmentId(), request.getWardId()) : null;
        if (newWard != null && !isSameWard(user.getWard(), newWard) && hasWardScopedRole(user) && !SecurityUtils.isSuperAdmin()) {
            throw new AccessDeniedException("Only a super admin can change the ward of a ward leader or representative");
        }

        // Update user details
        user.setFirstName(request.getFirstName());
        user.setLastName(request.getLastName());
        if (!isBlank(request.getEmail()) && !request.getEmail().trim().equalsIgnoreCase(user.getEmail())) {
            requireUnusedEmail(request.getEmail().trim());
            user.setEmail(request.getEmail().trim());
        }
        user.setPhoneNumber(request.getPhoneNumber());
        user.setAddress(request.getAddress());
        user.setNin(request.getNin());
        user.setCity(request.getCity());
        user.setZip(request.getZip());
        user.setStreet(request.getStreet());
        if (newWard != null) {
            user.setWard(newWard);
        }

        return toResponse(userRepository.save(user));
    }


    @Transactional
    public void changePassword(String email, ChangePasswordRequest request) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (!passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Current password is incorrect");
        }
        if (passwordEncoder.matches(request.newPassword(), user.getPassword())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a password different from your current one");
        }

        user.setPassword(passwordEncoder.encode(request.newPassword()));
        user.setMustChangePassword(false);
        userRepository.save(user);
    }

    @Override
    public void generatePasswordResetToken(String email) {
        User user = userRepository.findByemail(email);
        if (user != null) {
            String resetToken = jwtUtil.generatePasswordResetToken(user);
            user.setResetToken(resetToken);
            user.setResetTokenExpiryDateTime(LocalDateTime.now().plusHours(1)); // Token valid for 1 hour
            userRepository.save(user);
            String resetLink = "https://bauchi-mda.netlify.app/reset-password?token=" + resetToken;
            log.info("Reset link {}", resetLink);
            // publishResetLinkEvent(user.getEmail(), resetLink);

           // publisher.publishEvent(new EmailNotificationEvent(this, "password", ImmutableMap.of("recipient", user.getEmail(), "name", user.getFirstName(), "url", resetLink)));

        }else {
            throw new GlobalException("User not found");
        }

    }

    @Override
    public AdminUserResponse createAdminUser(UserAdminRequest request) {
        String email = request.getEmail().trim();
        requireUnusedEmail(email);
        Role role = roleRepository.findById(request.getRoleId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Role not found"));
        if (CITIZEN_ROLE.equals(role.getValue())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose an admin or staff role. Citizens register themselves");
        }
        if (role.getValue() != null && SecurityUtils.TOP_ROLES.contains(role.getValue().toUpperCase(java.util.Locale.ROOT))) {
            // Only a global admin creates super admins (or other global admins)
            SecurityUtils.requireGlobalAdmin(SecurityUtils.TOP_ROLE_DENIED);
        }
        boolean hasWard = hasWard(request.getLocalGovernmentId(), request.getWardId());
        if (!hasWard && WARD_LEADER_ROLE.equals(role.getValue())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a local government and ward for a ward leader");
        }

        User user = new User();
        user.setFirstName(request.getFirstName());
        user.setLastName(request.getLastName());
        user.setEmail(email);
        user.setPhoneNumber(request.getPhoneNumber());
        user.setStreet(request.getStreet());
        user.setAddress(request.getAddress());
        user.setCity(request.getCity());
        user.setZip(request.getZip());
        user.setNin(request.getNin());
        if (hasWard) {
            user.setWard(resolveWardForRequest(request.getLocalGovernmentId(), request.getWardId()));
        }
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setMustChangePassword(true);
        user.setCreatedAt(LocalDateTime.now());
        user.setCreateDate(LocalDate.now());
        user.setRole(role);
        user.setRoles(new ArrayList<>(List.of(role)));

        User saved = userRepository.save(user);
        log.info("{} created user {} with role {}", SecurityUtils.getCurrentUserEmail(), saved.getId(), role.getValue());
        publisher.publishEvent(new EmailNotificationEvent(this, "welcome-admin", Map.of(
                "recipient", email,
                "name", request.getFirstName() + " " + request.getLastName(),
                "role", role.getName(),
                "password", request.getPassword())));

        return AdminUserResponse.builder()
                .id(saved.getId())
                .firstName(saved.getFirstName())
                .lastName(saved.getLastName())
                .email(saved.getEmail())
                .role(role.getName())
                .roleId(role.getId())
                .address(saved.getAddress())
                .city(saved.getCity())
                .zip(saved.getZip())
                .street(saved.getStreet())
                .phoneNumber(saved.getPhoneNumber())
                .nin(saved.getNin())
                .permissions(role.getPermissions() == null ? List.of()
                        : role.getPermissions().stream().map(Permission::getName).toList())
                .build();
    }

    private UserResponse toResponse(User user) {
        return UserResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .phoneNumber(user.getPhoneNumber())
                .address(user.getAddress())
                .nin(user.getNin())
                .city(user.getCity())
                .state(user.getState())
                .street(user.getStreet())
                .zip(user.getZip())
                .roleName(user.roleNames())
                .roles(user.roleValues())
                .build();
    }

    /** Their ward decides which ward activity they can see, so they must not choose it themselves. */
    private static boolean hasWardScopedRole(User user) {
        return user.getRoles() != null && user.getRoles().stream().map(Role::getValue).anyMatch(WARD_SCOPED_ROLES::contains);
    }

    private static boolean isSameWard(Ward current, Ward requested) {
        return current != null && current.getId() != null && current.getId().equals(requested.getId());
    }

    /** Global admin and super admin accounts are changed or deleted by global admins only (or by themselves). */
    private static void requireGlobalAdminForTopUser(User user) {
        boolean top = user.getRoles() != null && user.getRoles().stream().map(Role::getValue)
                .anyMatch(value -> value != null && SecurityUtils.TOP_ROLES.contains(value.toUpperCase(java.util.Locale.ROOT)));
        if (top) {
            SecurityUtils.requireGlobalAdmin(SecurityUtils.TOP_USER_DENIED);
        }
    }

    private static boolean isCurrentUser(User user) {
        return user.getEmail() != null && user.getEmail().equalsIgnoreCase(SecurityUtils.getCurrentUserEmail());
    }

    private void requireUnusedEmail(String email) {
        if (userRepository.findByEmail(email).isPresent()) {
            throw new DuplicateResourceException("A user with this email already exists");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /** One without the other is rejected later by resolveWardForRequest. */
    private static boolean hasWard(String localGovernmentId, String wardId) {
        return !isBlank(localGovernmentId) || !isBlank(wardId);
    }

    private Ward resolveWardForRequest(String localGovernmentId, String wardId) {
        if (localGovernmentId == null || localGovernmentId.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "localGovernmentId is required");
        }
        if (wardId == null || wardId.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "wardId is required");
        }

        LocalGovernment localGovernment = localGovernmentRepository.findById(localGovernmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Local government not found"));

        Ward ward = wardRepository.findById(wardId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Ward not found"));

        if (ward.getLocalGovernment() == null || !localGovernment.getId().equals(ward.getLocalGovernment().getId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Ward does not belong to selected local government");
        }

        return ward;
    }

}
