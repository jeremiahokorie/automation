package com.automation.core.declaration.model;

import com.automation.core.declaration.dto.request.DeclarationRequest;
import com.automation.core.global.exception.ApiException;
import org.springframework.http.HttpStatus;

import java.time.LocalDateTime;

/**
 * The declaration and indemnity every applicant confirms before submitting, and the check that they did.
 * Change {@link #VERSION} whenever {@link #TEXT} changes, so each submission records which wording was accepted.
 */
public final class IndemnityDeclaration {

    public static final String VERSION = "1";
    public static final String TITLE = "Declaration and indemnity";
    public static final String CONFIRMATION_LABEL =
            "I confirm that the information I have provided is true and I accept the declaration and indemnity.";
    public static final String TEXT = """
            I declare that the information I have given in this application, including the description of what I \
            am applying for and any documents I have uploaded, is true, complete and correct to the best of my \
            knowledge, and that I am entitled to make this application.

            I understand that false, misleading or incomplete information, or forged documents, may lead to this \
            application being rejected, any registration, permit or certificate issued on it being suspended or \
            revoked, fees paid not being refunded, and legal action being taken against me.

            I agree to indemnify and hold harmless the State Government, its Ministries, Departments and Agencies, \
            and their officers and agents, against any claim, loss, damage, cost or liability arising from the \
            information or documents I have provided, or from my use of any approval granted on this application.

            I consent to the information in this application being processed and verified for the purpose of \
            deciding it.""";

    public static final int MIN_DESCRIPTION_LENGTH = 20;
    public static final int MAX_DESCRIPTION_LENGTH = 2000;

    private IndemnityDeclaration() {
    }

    public static ApplicationDeclaration accept(DeclarationRequest request) {
        return request == null ? accept(null, null) : accept(request.getDescription(), request.getDeclarationAccepted());
    }

    /** Checks the description and the confirmation, and records the acceptance; 400 if either is missing. */
    public static ApplicationDeclaration accept(String description, Boolean declarationAccepted) {
        String text = description == null ? "" : description.strip();
        if (text.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Describe what you are applying for");
        }
        if (text.length() < MIN_DESCRIPTION_LENGTH) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Describe what you are applying for in at least " + MIN_DESCRIPTION_LENGTH + " characters");
        }
        if (text.length() > MAX_DESCRIPTION_LENGTH) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "The description must be " + MAX_DESCRIPTION_LENGTH + " characters or fewer");
        }
        if (!Boolean.TRUE.equals(declarationAccepted)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Confirm the declaration and indemnity before you submit");
        }
        return new ApplicationDeclaration(text, LocalDateTime.now(), VERSION);
    }
}
