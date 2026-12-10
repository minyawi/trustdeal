package com.trustdeal.repo;

import com.trustdeal.domain.Merchant;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MerchantRepository extends JpaRepository<Merchant, Long> {

    Optional<Merchant> findByDomain(String domain);

    List<Merchant> findByDomainIn(Collection<String> domains);
}
