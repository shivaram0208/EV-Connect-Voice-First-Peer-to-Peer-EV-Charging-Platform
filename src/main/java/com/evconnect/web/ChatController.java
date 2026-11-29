package com.evconnect.web;

import com.evconnect.service.ChatService;
import com.evconnect.service.FileStorage;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/chats")
public class ChatController {
    record Open(Long stationId) {}
    record Text(String body) {}
    record Where(Double lat, Double lng) {}
    record Price(double price) {}
    record Answer(String action, Double counterPrice) {}

    private final ChatService chat;
    private final FileStorage files;

    public ChatController(ChatService chat, FileStorage files) {
        this.chat = chat;
        this.files = files;
    }

    @GetMapping
    public List<Map<String, Object>> list(@RequestAttribute Long userId) {
        return chat.list(userId);
    }

    @PostMapping
    public Map<String, Object> open(@RequestAttribute Long userId, @RequestBody Open r) {
        return chat.conversation(userId, chat.open(userId, r.stationId()).id);
    }

    @GetMapping("/{id}")
    public Map<String, Object> read(@RequestAttribute Long userId, @PathVariable Long id) {
        return chat.conversation(userId, id);
    }

    @PostMapping("/{id}/text")
    public void text(@RequestAttribute Long userId, @PathVariable Long id, @RequestBody Text r) {
        chat.sendText(userId, id, r.body());
    }

    @PostMapping("/{id}/image")
    public void image(@RequestAttribute Long userId, @PathVariable Long id, @RequestParam("file") MultipartFile file) {
        chat.conversation(userId, id); // membership check before the file is stored
        chat.sendImage(userId, id, files.saveImage(file));
    }

    @PostMapping("/{id}/location")
    public void location(@RequestAttribute Long userId, @PathVariable Long id, @RequestBody Where r) {
        chat.sendLocation(userId, id, r.lat(), r.lng());
    }

    @PostMapping("/{id}/offer")
    public void offer(@RequestAttribute Long userId, @PathVariable Long id, @RequestBody Price r) {
        chat.offer(userId, id, r.price());
    }

    @PostMapping("/offers/{offerId}")
    public void respond(@RequestAttribute Long userId, @PathVariable Long offerId, @RequestBody Answer r) {
        chat.respond(userId, offerId, r.action(), r.counterPrice());
    }
}
