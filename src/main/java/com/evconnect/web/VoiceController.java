package com.evconnect.web;

import com.evconnect.service.VoiceService;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
public class VoiceController {
    private final VoiceService voice;

    public VoiceController(VoiceService voice) {
        this.voice = voice;
    }

    @PostMapping("/api/voice")
    public Map<String, Object> handle(@RequestAttribute Long userId, @RequestBody VoiceService.Request request) {
        return voice.handle(userId, request);
    }
}
