package site.kuril.api.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConversationMessageItem {

    private String role;
    private String messageType;
    private String subType;
    private String content;
    private Integer step;
    private Integer sequence;
}
