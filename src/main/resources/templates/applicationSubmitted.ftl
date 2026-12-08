
<!DOCTYPE html>
<html>
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Application Submitted Successfully</title>
</head>

<body style="margin:0;padding:0;background:#f4f4f4;
             font-family:Arial,Helvetica,sans-serif;color:#333;">

<table width="100%" cellpadding="0" cellspacing="0"
       style="background:#f4f4f4;padding:25px 10px;">
    <tr>
        <td align="center">

            <table width="600" cellpadding="0" cellspacing="0"
                   style="max-width:600px;width:100%;background:#fff;">

                <!-- Header -->
                <tr>
                    <td style="background:#003366;padding:25px 35px;
                               border-bottom:5px solid #FFCC00;">
                        <table width="100%">
                            <tr>
                                <td width="85" valign="middle">
                                    <img
                                            src="https://upload.wikimedia.org/wikipedia/commons/thumb/5/5c/Coat_of_arms_of_Bauchi_State.png/1200px-Coat_of_arms_of_Bauchi_State.png"
                                            width="75"
                                            alt="Abia State Government"
                                            style="display:block;">
                                </td>
                                <td valign="middle" style="padding-left:15px;
                                    color:#fff;">
                                    <div style="font-family:Georgia,serif;
                                                font-size:22px;font-weight:bold;">
                                        ABIA STATE GOVERNMENT
                                    </div>
                                    <div style="font-size:14px;margin-top:5px;">
                                        MINISTRY OF DEVELOPMENT AFFAIRS
                                    </div>
                                </td>
                            </tr>
                        </table>
                    </td>
                </tr>

                <!-- Main Content -->
                <tr>
                    <td style="padding:40px 35px 20px;">

                        <h2 style="color:#003366;margin-top:0;">
                            Application Submitted Successfully!
                        </h2>

                        <p>Dear ${name},</p>

                        <p>
                            Thank you for submitting your application through
                            the Abia State Ministry of Development Affairs
                            (MDA) Workflow Automation Portal.
                        </p>

                        <p>
                            Your <strong>${applicationType}</strong>
                            application has been successfully received
                            and registered on our platform.
                        </p>

                        <!-- Application Details -->
                        <table width="100%" cellpadding="12"
                               cellspacing="0"
                               style="background:#F3F6FA;
                                      border:1px solid #E0E5ED;
                                      margin:25px 0;">
                            <tr>
                                <td colspan="2"
                                    style="color:#003366;font-weight:bold;
                                           font-size:15px;">
                                    APPLICATION DETAILS
                                </td>
                            </tr>

                            <tr>
                                <td style="border-top:1px solid #ddd;">
                                    Reference Number
                                </td>
                                <td style="border-top:1px solid #ddd;
                                           font-weight:bold;">
                                    ${applicationReference}
                                </td>
                            </tr>

                            <tr>
                                <td style="border-top:1px solid #ddd;">
                                    Application Type
                                </td>
                                <td style="border-top:1px solid #ddd;
                                           font-weight:bold;">
                                    ${applicationType}
                                </td>
                            </tr>

                            <tr>
                                <td style="border-top:1px solid #ddd;">
                                    Submission Date
                                </td>
                                <td style="border-top:1px solid #ddd;
                                           font-weight:bold;">
                                    ${submissionDate}
                                </td>
                            </tr>

                            <tr>
                                <td style="border-top:1px solid #ddd;">
                                    Current Status
                                </td>
                                <td style="border-top:1px solid #ddd;
                                           color:#B7791F;font-weight:bold;">
                                    ${status}
                                </td>
                            </tr>
                        </table>

                        <p>
                            Your application will be reviewed by the
                            relevant department. You will receive further
                            notifications as your application progresses
                            through the approval process.
                        </p>

                        <p>
                            You can log in to the portal at any time to
                            track your application and view updates.
                        </p>

                        <!-- Track Application Button -->
                        <table align="center" cellpadding="0" cellspacing="0"
                               style="margin:30px auto;">
                            <tr>
                                <td bgcolor="#003366"
                                    style="border-radius:4px;">
                                    <a href="${portalUrl}"
                                       target="_blank"
                                       style="display:inline-block;
                                              padding:14px 30px;
                                              color:#fff;
                                              text-decoration:none;
                                              font-weight:bold;">
                                        Track Your Application
                                    </a>
                                </td>
                            </tr>
                        </table>

                        <p>
                            Thank you for choosing Abia State Government
                            services.
                        </p>

                        <p>
                            <strong>Ministry of Development Affairs</strong>
                        </p>
                    </td>
                </tr>

                <!-- Support -->
                <tr>
                    <td style="background:#F8F8F8;padding:30px 35px;
                               border-top:1px solid #ddd;font-size:14px;">

                        <strong>Need Assistance?</strong>

                        <p>
                            For questions or assistance, contact our
                            support team at
                            <a href="mailto:support@mda.abia.gov.ng"
                               style="color:#003366;">
                                support@mda.abia.gov.ng
                            </a>.
                        </p>

                        <p>Office Hours: Monday-Friday, 8:00 AM - 5:00 PM</p>
                    </td>
                </tr>

                <!-- Footer -->
                <tr>
                    <td align="center"
                        style="background:#003366;color:#fff;
                               padding:22px;font-size:12px;">

                        <p>
                            © 2026 Abia State Government.
                            All rights reserved.
                        </p>

                        <p>
                            Privacy Policy | Terms of Service | Accessibility
                        </p>
                    </td>
                </tr>

            </table>
        </td>
    </tr>
</table>

</body>
</html>
