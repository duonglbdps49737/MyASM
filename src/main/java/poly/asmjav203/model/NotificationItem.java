package poly.asmjav203.model;

import java.time.LocalDateTime;
import lombok.Value;

@Value
public class NotificationItem {
    long id;
    String type;
    String message;
    String targetUrl;
    boolean read;
    LocalDateTime createdAt;
    String timeAgo;
}
