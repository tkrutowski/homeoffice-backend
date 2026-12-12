package net.focik.homeoffice.energy.infrastructure.jpa;

import lombok.RequiredArgsConstructor;
import net.focik.homeoffice.energy.domain.model.Bill;
import net.focik.homeoffice.energy.domain.port.secondary.BillRepository;
import net.focik.homeoffice.energy.infrastructure.mapper.JpaEnergyBillMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class BillRepositoryAdapter implements BillRepository {

    private final BillDtoRepository billDtoRepository;
    private final JpaEnergyBillMapper mapper;

    @Override
    @Transactional
    public Bill save(Bill bill) {
        return mapper.toDomain(billDtoRepository.save(mapper.toDto(bill)));
    }

    @Override
    public Optional<Bill> findById(Integer id) {
        return billDtoRepository.findById(id).map(mapper::toDomain);
    }

    @Override
    public List<Bill> findAll() {
        return billDtoRepository.findAll().stream().map(mapper::toDomain).toList();
    }

    @Override
    public void delete(Integer id) {
        billDtoRepository.deleteById(id);
    }
}
