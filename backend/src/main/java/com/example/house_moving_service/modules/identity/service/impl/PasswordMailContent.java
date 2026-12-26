package com.example.house_moving_service.modules.identity.service.impl;

/**
 * Nội dung thư mật khẩu, gồm bản HTML và bản chữ thuần cho ứng dụng thư không hiện HTML. Dùng bảng và style ngay trên thẻ
 * vì Gmail, Outlook bỏ phần lớn CSS khác.
 *
 * @param subject tiêu đề thư
 * @param text    bản chữ thuần
 * @param html    bản HTML
 */
record PasswordMailContent(String subject, String text, String html) {

    /**
     * @param firstTime true = đặt mật khẩu lần đầu, false = quên mật khẩu
     * @param validity  hạn liên kết, ví dụ "15 phút"
     */
    static PasswordMailContent of(String fullName, String link, boolean firstTime, String validity) {
        String subject = firstTime ? "Đặt mật khẩu cho tài khoản MoveFlow" : "Đặt lại mật khẩu MoveFlow";
        String title = firstTime ? "Chào mừng bạn đến với MoveFlow" : "Đặt lại mật khẩu";
        String intro = firstTime
                ? "MoveFlow vừa tạo tài khoản cho bạn. Bấm nút dưới đây để đặt mật khẩu và bắt đầu sử dụng."
                : "Chúng tôi nhận được yêu cầu đặt lại mật khẩu cho tài khoản của bạn. Bấm nút dưới đây để chọn mật khẩu mới.";
        String button = firstTime ? "Đặt mật khẩu" : "Đặt mật khẩu mới";
        String ignore = firstTime
                ? "Bạn không biết về tài khoản này? Hãy bỏ qua thư."
                : "Không phải bạn yêu cầu? Hãy bỏ qua thư này, mật khẩu hiện tại vẫn giữ nguyên.";

        String text = "Chào " + fullName + ",\n\n" + intro.replace("Bấm nút dưới đây", "Mở liên kết dưới đây")
                + "\n\n" + link
                + "\n\nLiên kết có hiệu lực trong " + validity + " và chỉ dùng được một lần."
                + "\n\n" + ignore + "\n\nMoveFlow\n";

        String html = TEMPLATE
                .replace("{{title}}", title)
                .replace("{{intro}}", intro)
                .replace("{{button}}", button)
                .replace("{{validity}}", validity)
                .replace("{{ignore}}", ignore)
                .replace("{{link}}", escape(link))
                // Tên do người dùng nhập: thay sau cùng để nội dung của nó không bị hiểu là chỗ điền
                .replace("{{name}}", escape(fullName));
        return new PasswordMailContent(subject, text, html);
    }

    private static String escape(String value) {
        return value == null ? "" : value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static final String TEMPLATE = """
            <!DOCTYPE html>
            <html lang="vi">
            <head>
              <meta charset="UTF-8">
              <meta name="viewport" content="width=device-width, initial-scale=1">
              <title>{{title}}</title>
            </head>
            <body style="margin:0;padding:0;background-color:#f1f5f9;">
              <div style="display:none;max-height:0;overflow:hidden;">Liên kết có hiệu lực trong {{validity}}.</div>
              <table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="background-color:#f1f5f9;">
                <tr>
                  <td align="center" style="padding:32px 16px;font-family:'Segoe UI',Roboto,Helvetica,Arial,sans-serif;">
                    <table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="max-width:520px;">
                      <tr>
                        <td style="padding:0 4px 20px;">
                          <table role="presentation" cellpadding="0" cellspacing="0">
                            <tr>
                              <td width="36" height="36" align="center" valign="middle" style="background-color:#ff5a1f;border-radius:10px;color:#ffffff;font-size:20px;font-weight:700;line-height:36px;">M</td>
                              <td style="padding-left:10px;font-size:18px;font-weight:700;color:#0f172a;">MoveFlow</td>
                            </tr>
                          </table>
                        </td>
                      </tr>
                      <tr>
                        <td style="background-color:#ffffff;border:1px solid #e2e8f0;border-radius:16px;padding:32px 28px;">
                          <h1 style="margin:0 0 20px;font-size:24px;line-height:32px;font-weight:700;color:#0f172a;">{{title}}</h1>
                          <p style="margin:0 0 12px;font-size:16px;line-height:26px;color:#334155;">Chào <strong>{{name}}</strong>,</p>
                          <p style="margin:0 0 28px;font-size:16px;line-height:26px;color:#334155;">{{intro}}</p>
                          <table role="presentation" width="100%" cellpadding="0" cellspacing="0">
                            <tr>
                              <td align="center" style="background-color:#d9420f;border-radius:12px;">
                                <a href="{{link}}" target="_blank" style="display:block;padding:15px 24px;font-size:16px;line-height:22px;font-weight:700;color:#ffffff;text-decoration:none;">{{button}}</a>
                              </td>
                            </tr>
                          </table>
                          <p style="margin:20px 0 0;font-size:14px;line-height:22px;color:#475569;">Liên kết có hiệu lực trong <strong>{{validity}}</strong> và chỉ dùng được một lần.</p>
                          <p style="margin:24px 0 0;padding-top:20px;border-top:1px solid #e2e8f0;font-size:14px;line-height:22px;color:#475569;">{{ignore}}</p>
                        </td>
                      </tr>
                      <tr>
                        <td style="padding:20px 4px 0;font-size:12px;line-height:19px;color:#64748b;">
                          Nút không bấm được? Chép đường dẫn này vào trình duyệt:<br>
                          <a href="{{link}}" target="_blank" style="color:#64748b;word-break:break-all;">{{link}}</a>
                          <p style="margin:16px 0 0;">Thư tự động từ MoveFlow, dịch vụ chuyển nhà trọn gói.</p>
                        </td>
                      </tr>
                    </table>
                  </td>
                </tr>
              </table>
            </body>
            </html>
            """;
}
