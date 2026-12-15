package com.conpet.qqbot.model;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GroupMessageEventReplyTest {
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void parsesReplyIndexNestedTextAuthorsAndImagesRecursively() throws Exception {
        GroupMessageEvent event = GroupMessageEvent.fromJson(objectMapper.readTree("""
                {
                  "id": "reply-1",
                  "group_openid": "group-1",
                  "content": "这是什么？",
                  "message_type": 103,
                  "author": {"member_openid":"sender-1","member_nickname":"提问者"},
                  "message_scene": {"ext":["msg_idx=CURRENT","ref_msg_idx=REFERENCE-1"]},
                  "msg_elements": [
                    {
                      "msg_idx":"REFERENCE-1",
                      "message_type":0,
                      "content":"原消息文字",
                      "author":{"member_openid":"other-1","member_nickname":"原发送者"},
                      "attachments":[{"url":"https://example.com/one.jpg","content_type":"image/jpeg","filename":"one.jpg","size":10}]
                    },
                    {
                      "msg_idx":"REFERENCE-2",
                      "message_type":103,
                      "content":"嵌套回复文字",
                      "msg_elements":[{
                        "msg_idx":"REFERENCE-3",
                        "message_type":0,
                        "content":"更深层文字",
                        "attachments":[{"url":"https://example.com/two.png","content_type":"image/png","filename":"two.png","size":20}]
                      }]
                    }
                  ]
                }
                """), true);

        assertTrue(event.isReplyMessage());
        assertEquals("REFERENCE-1", event.referenceMessageIndex());
        assertEquals(3, event.referencedElements().size());
        assertEquals("other-1", event.referencedElements().get(0).authorOpenid());
        assertEquals("原发送者", event.referencedElements().get(0).authorNickname());
        assertEquals("原消息文字\n嵌套回复文字\n更深层文字", event.referencedText());
        assertEquals(0, event.images().size());
        assertEquals(2, event.referencedImages().size());
        assertEquals(2, event.allImages().size());
        assertEquals("这是什么？", event.content());
    }

    @Test
    void referenceIndexAloneIdentifiesReplyAndNormalMessageIsNotReply() throws Exception {
        GroupMessageEvent reply = GroupMessageEvent.fromJson(objectMapper.readTree("""
                {
                  "id":"reply-2","group_openid":"group-1","content":"看看",
                  "message_type":103,"author":{"member_openid":"member-1"},
                  "message_scene":{"ext":["ref_msg_idx=REFERENCE-ONLY"]}
                }
                """), true);
        GroupMessageEvent normal = GroupMessageEvent.fromJson(objectMapper.readTree("""
                {"id":"normal","group_openid":"group-1","content":"你好","message_type":0,"author":{"member_openid":"member-1"}}
                """), true);

        assertTrue(reply.isReplyMessage());
        assertEquals("REFERENCE-ONLY", reply.referenceMessageIndex());
        assertEquals("", reply.referencedText());
        assertFalse(normal.isReplyMessage());
    }
}
