package com.papertrail.service;

import com.papertrail.dto.PublicUser;
import com.papertrail.entity.Category;
import com.papertrail.entity.User;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** Administration: users, roles/permissions, categories, system health. */
public interface AdminService {

    List<PublicUser> listUsers(User admin);

    PublicUser createUser(User admin, String name, String email, String role, String ip);

    PublicUser updateUser(User admin, long id, String role, Boolean active, String ip);

    void deleteUser(User admin, long id, String ip);

    Map<String, Object> roleMatrix(User admin);

    java.util.List<String> updateRolePermissions(User admin, String role, List<String> permissions, String ip);

    List<Category> listCategories(User admin);

    Category createCategory(User admin, String name, String description, String ip);

    Category updateCategory(User admin, long id, String name, String description, String ip);

    void deleteCategory(User admin, long id, String ip);

    Map<String, Object> systemHealth(User admin);
}
