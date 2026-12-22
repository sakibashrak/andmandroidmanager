package com.example.admandroidmanager.data.api

/** The /api/organizations endpoints (root admins only), as in mdm_frontend's api/organizations.ts. */
class OrganizationsApi(private val client: ApiClient) {

    /** Deleted organizations are left out unless [includeDeleted]. */
    suspend fun list(token: String, includeDeleted: Boolean = false): List<Organization> {
        val query = if (includeDeleted) "?includeDeleted=true" else ""
        return client.get<OrganizationsResponse>("/api/organizations$query", token).organizations
    }
}
