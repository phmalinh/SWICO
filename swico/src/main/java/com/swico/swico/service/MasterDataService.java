package com.swico.swico.service;

import com.swico.swico.dto.MasterDataResponse;
import com.swico.swico.dto.LineUpsertRequest;
import com.swico.swico.dto.ProductUpsertRequest;
import com.swico.swico.dto.ShiftUpsertRequest;
import com.swico.swico.dto.UserResponse;
import com.swico.swico.entity.Line;
import com.swico.swico.entity.Product;
import com.swico.swico.entity.Shift;
import com.swico.swico.entity.ProductProcess;
import com.swico.swico.entity.Role;
import com.swico.swico.repository.LineRepository;
import com.swico.swico.repository.MachineRepository;
import com.swico.swico.repository.ProductRepository;
import com.swico.swico.repository.DailyProductionReportRepository;
import com.swico.swico.repository.EmployeeSkillRepository;
import com.swico.swico.repository.ShiftRepository;
import com.swico.swico.repository.ProductProcessRepository;
import com.swico.swico.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import com.swico.swico.dto.ProductWithProcessesResponse;
import com.swico.swico.dto.ProcessDto;

import java.util.Map;
import java.util.stream.Collectors;

@Service
public class MasterDataService {

    private final ProductRepository productRepository;
    private final LineRepository lineRepository;
    private final MachineRepository machineRepository;
    private final DailyProductionReportRepository reportRepository;
    private final EmployeeSkillRepository employeeSkillRepository;
    private final ShiftRepository shiftRepository;
    private final ProductProcessRepository productProcessRepository;
    private final UserRepository userRepository;

    public MasterDataService(ProductRepository productRepository, LineRepository lineRepository, MachineRepository machineRepository, DailyProductionReportRepository reportRepository, EmployeeSkillRepository employeeSkillRepository, ShiftRepository shiftRepository, ProductProcessRepository productProcessRepository, UserRepository userRepository) {
        this.productRepository = productRepository;
        this.lineRepository = lineRepository;
        this.machineRepository = machineRepository;
        this.reportRepository = reportRepository;
        this.employeeSkillRepository = employeeSkillRepository;
        this.shiftRepository = shiftRepository;
        this.productProcessRepository = productProcessRepository;
        this.userRepository = userRepository;
    }
    @Transactional(readOnly = true)
    public List<ProductWithProcessesResponse> getProductsWithProcesses() {
        // lấy danh sách sản phẩm
        List<Product> products = productRepository.findAll();
        // lấy toàn bộ công đoạn và gom nhóm theo productId
        Map<Long, List<ProcessDto>> processesByProduct =
                productProcessRepository.findAllWithProduct()
                        .stream()
                        .map(this::toProcessDto)
                        .collect(Collectors.groupingBy(
                                ProcessDto::productId
                        ));
        // lhép sản phẩm với danh sách công đoạn
        return products.stream()
                .map(product -> new ProductWithProcessesResponse(
                        product.getId(),
                        product.getPartNumber(),
                        product.getPartName(),
                        product.getCustomer(),
                        product.getCycleTimeSeconds(),
                        processesByProduct.getOrDefault(
                                product.getId(),
                                List.of()
                        )
                ))
                .toList();
    }
    public List<MasterDataResponse> getProducts() {
        return productRepository.findAll().stream()
                .map(p -> new MasterDataResponse(
                        p.getId(),
                        p.getPartNumber(),
                        p.getPartName(),
                        p.getCustomer(),
                        p.getCycleTimeSeconds(),
                        null
                ))
                .toList();
    }

    public List<MasterDataResponse> getLines() {
        return lineRepository.findAll().stream()
                .map(l -> new MasterDataResponse(l.getId(), l.getLineCode(), l.getDescription(), null, null, null))
                .toList();
    }

    public List<MasterDataResponse> getShifts() {
        return shiftRepository.findAll().stream()
                .map(s -> new MasterDataResponse(s.getId(), null, s.getShiftName(), null, null, s.getStandardTimeMinutes()))
                .toList();
    }

    public List<UserResponse> getLeaders() {
        List<com.swico.swico.entity.User> leaders = userRepository.findByRoleAndActiveTrueOrderByFullNameAscUsernameAsc(Role.ROLE_LEADER);
        if (leaders.isEmpty()) {
            leaders = userRepository.findByActiveTrueOrderByFullNameAscUsernameAsc().stream()
                    .filter(user -> user.getRole() == Role.ROLE_MANAGER || user.getRole() == Role.ROLE_ADMIN)
                    .toList();
        }
        return leaders.stream()
                .map(UserResponse::fromEntity)
                .toList();
    }

    public MasterDataResponse saveProduct(ProductUpsertRequest request) {
        Product saved = upsertProduct(
                request.partNumber(),
                request.partName(),
                request.customer(),
                request.cycleTimeSeconds()
        );
        return new MasterDataResponse(
                saved.getId(),
                saved.getPartNumber(),
                saved.getPartName(),
                saved.getCustomer(),
                saved.getCycleTimeSeconds(),
                null
        );
    }

    public MasterDataResponse saveLine(LineUpsertRequest request) {
        Line saved = upsertLine(request.lineCode(), request.description());
        return new MasterDataResponse(saved.getId(), saved.getLineCode(), saved.getDescription(), null, null, null);
    }

    public MasterDataResponse saveShift(ShiftUpsertRequest request) {
        Shift saved = upsertShift(request.shiftName(), request.standardTimeMinutes());
        return new MasterDataResponse(saved.getId(), null, saved.getShiftName(), null, null, saved.getStandardTimeMinutes());
    }

    public MasterDataResponse updateProduct(Long id, ProductUpsertRequest request) {
        Product product = productRepository.findById(id).orElseThrow();
        product.setPartNumber(request.partNumber());
        product.setPartName(request.partName());
        product.setCustomer(request.customer());
        product.setCycleTimeSeconds(request.cycleTimeSeconds());
        Product saved = productRepository.save(product);
        return new MasterDataResponse(
                saved.getId(),
                saved.getPartNumber(),
                saved.getPartName(),
                saved.getCustomer(),
                saved.getCycleTimeSeconds(),
                null
        );
    }

    public java.util.List<com.swico.swico.dto.ProcessDto> getProcessesByProduct(Long productId) {
        return productProcessRepository.findByProductIdOrderBySequence(productId).stream()
                .map(this::toProcessDto)
                .toList();
    }

    public com.swico.swico.dto.ProcessDto addProcessToProduct(Long productId, com.swico.swico.dto.ProcessUpsertRequest req) {
        Product product = productRepository.findById(productId).orElseThrow();
        ProductProcess pp = new ProductProcess();
        pp.setProduct(product);
        pp.setProcessCode(req.processCode());
        pp.setProcess(req.process());
        pp.setSequence(req.sequence());
        pp.setLineCode(req.lineCode());
        pp.setMachineCode(req.machineCode());
        pp.setCycleTimeSeconds(req.cycleTimeSeconds());
        pp.setActive(req.active() != null ? req.active() : true);
        ProductProcess saved = productProcessRepository.save(pp);
        return toProcessDto(saved);
    }

    public com.swico.swico.dto.ProcessDto updateProcess(Long id, com.swico.swico.dto.ProcessUpsertRequest req) {
        ProductProcess pp = productProcessRepository.findById(id).orElseThrow();
        pp.setProcessCode(req.processCode());
        pp.setProcess(req.process());
        pp.setSequence(req.sequence());
        pp.setLineCode(req.lineCode());
        pp.setMachineCode(req.machineCode());
        pp.setCycleTimeSeconds(req.cycleTimeSeconds());
        pp.setActive(req.active() != null ? req.active() : true);
        ProductProcess saved = productProcessRepository.save(pp);
        return toProcessDto(saved);
    }

    private com.swico.swico.dto.ProcessDto toProcessDto(ProductProcess process) {
        return new com.swico.swico.dto.ProcessDto(
                process.getId(),
                process.getProduct().getId(),
                process.getProcessCode(),
                process.getProcess(),
                process.getSequence(),
                process.getLineCode(),
                process.getMachineCode(),
                process.getCycleTimeSeconds(),
                process.getActive() != null ? process.getActive() : true
        );
    }

    public void deleteProcess(Long id) {
        ProductProcess process = productProcessRepository.findById(id).orElseThrow();
        java.util.List<String> blockers = new java.util.ArrayList<>();
        if (reportRepository.existsByProcessIdToken(String.valueOf(id))) {
            blockers.add("báo cáo sản xuất");
        }
        if (employeeSkillRepository.existsByProductProcessId(id)) {
            blockers.add("theo dõi năng lực nhân viên");
        }
        if (!blockers.isEmpty()) {
            throw new IllegalStateException("Không thể xóa công đoạn " + process.getProcess() + " vì vẫn còn dữ liệu liên quan: " + String.join(", ", blockers) + ". Vui lòng xóa hoặc chuyển dữ liệu liên quan trước.");
        }
        productProcessRepository.deleteById(id);
    }

    public MasterDataResponse updateLine(Long id, LineUpsertRequest request) {
        Line line = lineRepository.findById(id).orElseThrow();
        line.setLineCode(request.lineCode());
        line.setDescription(request.description());
        Line saved = lineRepository.save(line);
        return new MasterDataResponse(saved.getId(), saved.getLineCode(), saved.getDescription(), null, null, null);
    }

    public MasterDataResponse updateShift(Long id, ShiftUpsertRequest request) {
        Shift shift = shiftRepository.findById(id).orElseThrow();
        shift.setShiftName(request.shiftName());
        shift.setStandardTimeMinutes(request.standardTimeMinutes());
        Shift saved = shiftRepository.save(shift);
        return new MasterDataResponse(saved.getId(), null, saved.getShiftName(), null, null, saved.getStandardTimeMinutes());
    }

    @Transactional
    public void deleteProduct(Long id) {
        java.util.List<String> blockers = new java.util.ArrayList<>();
        if (productProcessRepository.existsByProductId(id)) {
            blockers.add("công đoạn");
        }
        if (reportRepository.existsByProductId(id)) {
            blockers.add("báo cáo sản xuất");
        }
        if (employeeSkillRepository.existsByProductId(id)) {
            blockers.add("theo dõi năng lực nhân viên");
        }
        if (!blockers.isEmpty()) {
            throw new IllegalStateException("Không thể xóa mã hàng này vì vẫn còn dữ liệu liên quan: " + String.join(", ", blockers) + ". Vui lòng xóa hoặc chuyển dữ liệu liên quan trước.");
        }
        productRepository.deleteById(id);
    }

    public void deleteLine(Long id) {
        Line line = lineRepository.findById(id).orElseThrow();
        java.util.List<String> blockers = new java.util.ArrayList<>();
        if (machineRepository.existsByLineId(id)) {
            blockers.add("thiết bị");
        }
        if (productProcessRepository.existsByLineCodeToken(line.getLineCode())) {
            blockers.add("công đoạn");
        }
        if (reportRepository.existsByLineId(id)) {
            blockers.add("báo cáo sản xuất");
        }
        if (userRepository.existsByLineCode(line.getLineCode())) {
            blockers.add("tài khoản người dùng");
        }
        if (!blockers.isEmpty()) {
            throw new IllegalStateException("Không thể xóa chuyền " + line.getLineCode() + " vì vẫn còn dữ liệu liên quan: " + String.join(", ", blockers) + ". Vui lòng xóa hoặc chuyển dữ liệu liên quan trước.");
        }
        lineRepository.deleteById(id);
    }

    public void deleteShift(Long id) {
        if (reportRepository.existsByShiftId(id)) {
            throw new IllegalStateException("Không thể xóa ca này vì vẫn còn dữ liệu liên quan: báo cáo sản xuất. Vui lòng xóa hoặc chuyển dữ liệu liên quan trước.");
        }
        shiftRepository.deleteById(id);
    }

    public Product upsertProduct(String partNumber, String partName, String customer, BigDecimal cycleTimeSeconds) {
        return productRepository.findByPartNumber(partNumber)
                .map(existing -> {
                    existing.setPartName(partName);
                    existing.setCustomer(customer);
                    existing.setCycleTimeSeconds(cycleTimeSeconds);
                    return productRepository.save(existing);
                })
                .orElseGet(() -> {
                    Product product = new Product();
                    product.setPartNumber(partNumber);
                    product.setPartName(partName);
                    product.setCustomer(customer);
                    product.setCycleTimeSeconds(cycleTimeSeconds);
                    return productRepository.save(product);
                });
    }

    public Line upsertLine(String lineCode, String description) {
        return lineRepository.findByLineCode(lineCode)
                .map(existing -> {
                    existing.setDescription(description);
                    return lineRepository.save(existing);
                })
                .orElseGet(() -> {
                    Line line = new Line();
                    line.setLineCode(lineCode);
                    line.setDescription(description);
                    return lineRepository.save(line);
                });
    }

    public Shift upsertShift(String shiftName, Integer standardTimeMinutes) {
        String normalized = shiftName != null ? shiftName.trim() : null;
        return shiftRepository.findByShiftName(normalized)
                .map(existing -> {
                    existing.setStandardTimeMinutes(standardTimeMinutes);
                    return shiftRepository.save(existing);
                })
                .orElseGet(() -> {
                    Shift shift = new Shift();
                    shift.setShiftName(normalized);
                    shift.setStandardTimeMinutes(standardTimeMinutes);
                    return shiftRepository.save(shift);
                });
    }
    @Transactional
    public void deleteAllProcesses() {
        for (ProductProcess process : productProcessRepository.findAll()) {
            assertProcessCanBeDeleted(process);
        }
        productProcessRepository.deleteAll();
    }

    @Transactional
    public void deleteAllProducts() {
        for (Product product : productRepository.findAll()) {
            assertProductCanBeDeleted(product.getId());
        }
        deleteAllProcesses();
        productRepository.deleteAll();
    }
    @Transactional
    public void deleteAllLines() {
        for (Line line : lineRepository.findAll()) {
            assertLineCanBeDeleted(line.getId());
        }
        lineRepository.deleteAll();
    }

    private void assertProcessCanBeDeleted(ProductProcess process) {
        java.util.List<String> blockers = new java.util.ArrayList<>();
        Long id = process.getId();
        if (reportRepository.existsByProcessIdToken(String.valueOf(id))) {
            blockers.add("báo cáo sản xuất");
        }
        if (employeeSkillRepository.existsByProductProcessId(id)) {
            blockers.add("theo dõi năng lực nhân viên");
        }
        if (!blockers.isEmpty()) {
            throw new IllegalStateException("Không thể xóa công đoạn " + process.getProcess() + " vì vẫn còn dữ liệu liên quan: " + String.join(", ", blockers) + ". Vui lòng xóa hoặc chuyển dữ liệu liên quan trước.");
        }
    }
    private void assertProductCanBeDeleted(Long id) {
        java.util.List<String> blockers = new java.util.ArrayList<>();
        if (reportRepository.existsByProductId(id)) {
            blockers.add("báo cáo sản xuất");
        }
        if (employeeSkillRepository.existsByProductId(id)) {
            blockers.add("theo dõi năng lực nhân viên");
        }
        if (!blockers.isEmpty()) {
            throw new IllegalStateException("Không thể xóa mã hàng này vì vẫn còn dữ liệu liên quan: " + String.join(", ", blockers) + ". Vui lòng xóa hoặc chuyển dữ liệu liên quan trước.");
        }
    }
    private void assertLineCanBeDeleted(Long id) {
        Line line = lineRepository.findById(id).orElseThrow();
        java.util.List<String> blockers = new java.util.ArrayList<>();
        if (machineRepository.existsByLineId(id)) {
            blockers.add("thiết bị");
        }
        if (productProcessRepository.existsByLineCodeToken(line.getLineCode())) {
            blockers.add("công đoạn");
        }
        if (reportRepository.existsByLineId(id)) {
            blockers.add("báo cáo sản xuất");
        }
        if (userRepository.existsByLineCode(line.getLineCode())) {
            blockers.add("tài khoản người dùng");
        }
        if (!blockers.isEmpty()) {
            throw new IllegalStateException("Không thể xóa chuyền này vì vẫn còn dữ liệu liên quan: " + String.join(", ", blockers) + ". Vui lòng xóa hoặc chuyển dữ liệu liên quan trước.");
        }
    }
}
