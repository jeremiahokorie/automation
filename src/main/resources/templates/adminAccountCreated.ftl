<#ftl output_format="HTML">
<!DOCTYPE html>
<html>
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Your portal account</title>
</head>
<body style="margin:0;padding:0;background:#f4f4f4;font-family:Arial,Helvetica,sans-serif;color:#333;">
<table width="100%" cellpadding="0" cellspacing="0" style="background:#f4f4f4;padding:25px 10px;">
    <tr>
        <td align="center">
            <table width="600" cellpadding="0" cellspacing="0" style="max-width:600px;width:100%;background:#fff;">
                <tr>
                    <td style="background:#003366;padding:25px 35px;border-bottom:5px solid #FFCC00;color:#fff;
                               font-family:Georgia,serif;font-size:22px;font-weight:bold;">
                        ABIA STATE GOVERNMENT
                    </td>
                </tr>
                <tr>
                    <td style="padding:35px;">
                        <h2 style="color:#003366;margin-top:0;">Your portal account is ready</h2>
                        <p>Dear ${name},</p>
                        <p>An account has been created for you on the Abia State MDA Portal as <strong>${role}</strong>.</p>

                        <table width="100%" cellpadding="12" cellspacing="0"
                               style="background:#F3F6FA;border:1px solid #E0E5ED;margin:25px 0;">
                            <tr>
                                <td width="40%">Email</td>
                                <td><strong>${recipient}</strong></td>
                            </tr>
                            <tr>
                                <td style="border-top:1px solid #ddd;">Default password</td>
                                <td style="border-top:1px solid #ddd;font-family:'Courier New',monospace;"><strong>${password}</strong></td>
                            </tr>
                        </table>

                        <p>You will be asked to create a new password the first time you sign in.</p>
                        <p style="margin:30px 0;">
                            <a href="${portalUrl}" style="background:#003366;color:#fff;padding:14px 28px;
                               text-decoration:none;border-radius:4px;">Sign in</a>
                        </p>
                        <p style="font-size:13px;color:#666;">
                            Never share this password. If you were not expecting this account, contact your administrator.
                        </p>
                    </td>
                </tr>
            </table>
        </td>
    </tr>
</table>
</body>
</html>
