package com.trustdeal.api;

import com.trustdeal.domain.UserInterest;
import com.trustdeal.repo.UserInterestRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/interests")
public class InterestController {

    private final UserInterestRepository interestRepository;

    public InterestController(UserInterestRepository interestRepository) {
        this.interestRepository = interestRepository;
    }

    @GetMapping
    public List<UserInterest> list(@RequestParam(defaultValue = "demo") String userId) {
        return interestRepository.findByUserIdAndActiveTrue(userId);
    }

    @PostMapping
    public UserInterest add(@RequestBody InterestRequest request,
                            @RequestParam(defaultValue = "demo") String userId) {
        if (request.type() == null || request.value() == null || request.value().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Type et valeur obligatoires");
        }
        UserInterest interest = new UserInterest();
        interest.setUserId(userId);
        interest.setType(request.type().toUpperCase());
        interest.setValue(request.value().trim());
        interest.setMaxPrice(request.maxPrice());
        interest.setActive(true);
        return interestRepository.save(interest);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        if (!interestRepository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Intérêt introuvable");
        }
        interestRepository.deleteById(id);
    }
}
