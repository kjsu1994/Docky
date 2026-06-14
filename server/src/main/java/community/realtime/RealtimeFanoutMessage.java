package community.realtime;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class RealtimeFanoutMessage {
    private String destination;
    private String payloadJson;
    private String messageId;
    private String publishedAt;
    private String publisherId;

    public RealtimeFanoutMessage(String destination, String payloadJson) {
        this.destination = destination;
        this.payloadJson = payloadJson;
    }
}
