package com.automation.core.declaration.dto.request;

/**
 * What every application form sends besides its own fields: the applicant's description of what they are
 * applying for, and their confirmation of the declaration and indemnity (GET /api/declaration).
 */
public interface DeclarationRequest {

    String getDescription();

    Boolean getDeclarationAccepted();
}
