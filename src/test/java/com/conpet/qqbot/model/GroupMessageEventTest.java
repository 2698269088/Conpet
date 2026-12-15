package com.conpet.qqbot.model;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GroupMessageEventTest {
    @Test
    void parsesImageAttachmentsAndFiltersOtherFiles() throws Exception {
        GroupMessageEvent event = GroupMessageEvent.fromJson(new ObjectMapper().readTree("""
                {
                  "id": "message-1",
                  "group_openid": "group-1",
                  "content": "这是什么",
                  "author": {"member_openid": "member-1", "member_nickname": "成员"},
                  "attachments": [
                    {"url":"https://example.com/image.jpg","content_type":"image/jpeg","filename":"photo.jpg","width":100,"height":80,"size":1234},
                    {"url":"https://example.com/file.zip","content_type":"file","filename":"file.zip","size":20}
                  ]
                }
                """), true);

        assertEquals(2, event.attachments().size());
        assertEquals(1, event.images().size());
        MessageAttachment image = event.images().get(0);
        assertEquals("photo.jpg", image.filename());
        assertEquals(100, image.width());
        assertEquals(1234, image.size());
    }
}
