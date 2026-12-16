package dev.research.papers;

import java.io.IOException;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@Profile("local")
@RequestMapping("/api/v1/papers")
public class PaperController {
    private final PassageStore store;

    public PaperController(PassageStore store) {
        this.store = store;
    }

    public record Receipt(UUID paper, int passages) {}
    public enum Strategy { keyword, semantic }

    @PostMapping(consumes = "multipart/form-data")
    @ResponseStatus(HttpStatus.CREATED)
    public Receipt upload(@RequestPart("file") MultipartFile file) {
        try {
            var passages = new PdfReader().read(file.getBytes());
            var id = UUID.randomUUID();
            store.insert(id, passages);
            return new Receipt(id, passages.size());
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Unsupported or unreadable PDF");
        }
    }

    @GetMapping("/{paper}/search")
    public List<PassageStore.Hit> search(@PathVariable UUID paper, @RequestParam String q,
            @RequestParam(defaultValue = "5") int limit,
            @RequestParam(defaultValue = "semantic") Strategy strategy) {
        if (q.isBlank() || q.length() > 500 || limit < 1 || limit > 20)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return store.search(paper, q.strip(), limit, strategy == Strategy.semantic);
    }
}
