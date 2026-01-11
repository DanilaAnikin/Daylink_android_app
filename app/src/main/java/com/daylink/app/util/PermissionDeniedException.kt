package com.daylink.app.util

/**
 * Exception thrown when a user attempts an operation they don't have permission to perform.
 *
 * This exception is typically thrown by repository methods when checking workspace role permissions.
 * For example, a VIEWER role user attempting to edit or delete projects/issues will receive this exception.
 *
 * @param message Description of the permission violation
 *
 * @see com.daylink.app.data.local.entities.WorkspaceRole
 * @see com.daylink.app.data.repository.ProjectRepositoryImpl
 * @see com.daylink.app.data.repository.IssueRepositoryImpl
 */
class PermissionDeniedException(message: String) : Exception(message)
