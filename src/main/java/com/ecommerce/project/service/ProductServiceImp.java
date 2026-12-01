package com.ecommerce.project.service;

import com.ecommerce.project.util.PaginationUtils;
import lombok.extern.slf4j.Slf4j;
import com.ecommerce.project.constants.SystemConstants;
import com.ecommerce.project.exception.EcommerceException;
import com.ecommerce.project.exception.ResourceNotFoundException;
import com.ecommerce.project.model.Cart;
import com.ecommerce.project.model.Category;
import com.ecommerce.project.model.Product;
import com.ecommerce.project.payload.ProductDTO;
import com.ecommerce.project.response.ProductResponse;
import com.ecommerce.project.repository.CartRepository;
import com.ecommerce.project.repository.CategoryRepository;
import com.ecommerce.project.repository.ProductRepository;
import com.ecommerce.project.util.AuthUtil;
import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Slf4j
public class ProductServiceImp implements ProductService{

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private CartService cartService;

    @Autowired
    private CartRepository cartRepository;

    @Autowired
    private ModelMapper modelMapper;

    @Autowired
    private AuthUtil authUtil;

    @Value("${pagination.product.allowed-sort-fields}")
    private Set<String> allowedSortFields;

    @Override
    @Transactional
    public ProductDTO createProduct(ProductDTO productDto, Long categoryId) {
        log.info("ProductServiceImp => createProduct : In");
        Product product = modelMapper.map(productDto, Product.class);
        Category category = categoryRepository.findById(categoryId).orElseThrow(
                () -> new ResourceNotFoundException("Category", "categoryId", categoryId));
        product.setCategory(category);
        if(productRepository.existsByProductName(product.getProductName())){
            throw new EcommerceException("Product with the name " + product.getProductName() + " already exists !!!");
        }
        BigDecimal specialPrice = product.getPrice().subtract(
                product.getDiscount().multiply(BigDecimal.valueOf(0.01)).multiply(
                        product.getPrice()));
        product.setSpecialPrice(specialPrice.setScale(2, RoundingMode.HALF_UP));
        product.setImage("default.png");
        product.setStatus(SystemConstants.ACTIVE);
        product.setSeller(authUtil.loggedInUser());
        product.setCreatedBy(authUtil.loggedInUser().getUserName());
        product.setLastUpdatedBy(authUtil.loggedInUser().getUserName());
        product.setCreatedOn(LocalDateTime.now());
        product.setLastUpdatedOn(LocalDateTime.now());
        Product createdProduct = productRepository.save(product);
        log.info("ProductServiceImp => createProduct : Out");
        return modelMapper.map(createdProduct, ProductDTO.class);
    }

    @Override
    public ProductResponse getAllProducts(Integer pageNumber, Integer pageSize, String sortBy, String sortOrder) {
        log.info("ProductServiceImp => getAllProducts : In");
        Pageable pageDetails = PaginationUtils.createPageRequest(pageNumber, pageSize, sortBy,
                sortOrder, allowedSortFields);
        Page<Product> productPage = productRepository.findAll(pageDetails);
        List<Product> products = productPage.getContent();
        if(products.isEmpty()){
            throw new EcommerceException("Products are not yet created!!!");
        }
        List<ProductDTO> productDTOS = products.stream().map(product -> modelMapper.map(product, ProductDTO.class))
                .collect(Collectors.toList());
        ProductResponse productResponse = new ProductResponse();
        productResponse.setContent(productDTOS);
        productResponse.setPageNumber(productPage.getNumber());
        productResponse.setPageSize(productPage.getSize());
        productResponse.setTotalElements(productPage.getTotalElements());
        productResponse.setTotalPages(productPage.getTotalPages());
        productResponse.setLastPage(productPage.isLast());
        log.info("ProductServiceImp => getAllProducts : Out");
        return productResponse;
    }

    @Override
    @Transactional
    public ProductDTO deleteProduct(Long productId, Boolean validationForLoginUser) {
        log.info("ProductServiceImp => deleteProduct : In");
        Product product = productRepository.findById(productId).orElseThrow(
                () -> new ResourceNotFoundException("Product", "productId", productId)
        );
        if(product.getStatus() == SystemConstants.ACTIVE){
            if(validationForLoginUser && !product.getSeller().getUserId().equals(authUtil.loggedInUser().getUserId())){
                throw new EcommerceException(
                        "You do not have permission to modify or delete this product."
                );
            }
            product.setStatus(SystemConstants.INACTIVE);
            product.setLastUpdatedBy(authUtil.loggedInUser().getUserName());
            product.setLastUpdatedOn(LocalDateTime.now());
            Product updatedProduct = productRepository.save(product);
            List<Cart> carts = cartRepository.findByProductId(updatedProduct.getProductId());
            carts.forEach(cart -> cartService.deleteProductFromCart(cart.getCartId(), productId));
            log.info("ProductServiceImp => deleteProduct : Out");
            return modelMapper.map(updatedProduct, ProductDTO.class);
        }else {
            return modelMapper.map(product, ProductDTO.class);
        }
    }

    @Override
    @Transactional
    public ProductDTO updateProduct(ProductDTO productDto, Long productId) {
        log.info("ProductServiceImp => updateProduct : In");
        Product product = modelMapper.map(productDto, Product.class);
        Product productFromDb = productRepository.findByProductIdAndStatus(productId, SystemConstants.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("Product", "productId", productId));
        if(!productFromDb.getSeller().getUserId().equals(authUtil.loggedInUser().getUserId())){
            throw new EcommerceException(
                    "You do not have permission to modify or delete this product."
            );
        }
        productFromDb.setProductName(product.getProductName());
        productFromDb.setDescription(product.getDescription());
        productFromDb.setPrice(product.getPrice());
        productFromDb.setDiscount(product.getDiscount());
        BigDecimal specialPrice = product.getPrice().subtract(
                product.getDiscount().multiply(BigDecimal.valueOf(0.01)).multiply(
                        product.getPrice()));
        productFromDb.setSpecialPrice(specialPrice.setScale(2, RoundingMode.HALF_UP));
        productFromDb.setQuantity(product.getQuantity());
        productFromDb.setLastUpdatedBy(authUtil.loggedInUser().getUserName());
        productFromDb.setLastUpdatedOn(LocalDateTime.now());
        Product updatedProduct = productRepository.save(productFromDb);

        List<Cart> carts = cartRepository.findByProductId(updatedProduct.getProductId());
        carts.forEach(cart -> cartService.updateProductInCarts(cart.getCartId(), productId));
        log.info("ProductServiceImp => updateProduct : Out");
        return modelMapper.map(updatedProduct, ProductDTO.class);
    }

    @Override
    public ProductDTO getProductById(Long productId) {
        log.info("ProductServiceImp => getProductById : In");
        Optional<Product> product = productRepository.findById(productId);
        if(product.isPresent()){
            log.info("ProductServiceImp => getProductById : Out");
            return  modelMapper.map(product.get(), ProductDTO.class);
        }else {
            throw new ResourceNotFoundException("Product", "productId", productId);
        }
    }

    @Override
    public ProductResponse getAllActiveProducts(Integer pageNumber, Integer pageSize, String sortBy, String sortOrder) {
        log.info("ProductServiceImp => getAllActiveProducts : In");
        Pageable pageDetails = PaginationUtils.createPageRequest(pageNumber, pageSize, sortBy,
                sortOrder, allowedSortFields);
        Page<Product> productPage = productRepository.findAllByStatus(SystemConstants.ACTIVE, pageDetails);
        List<Product> products = productPage.getContent();
        if(products.isEmpty()){
            throw new EcommerceException("Products are not yet created!!!");
        }
        List<ProductDTO> productDTOS = products.stream().map(product -> modelMapper.map(product, ProductDTO.class))
                .collect(Collectors.toList());
        ProductResponse productResponse = new ProductResponse();
        productResponse.setContent(productDTOS);
        productResponse.setPageNumber(productPage.getNumber());
        productResponse.setPageSize(productPage.getSize());
        productResponse.setTotalElements(productPage.getTotalElements());
        productResponse.setTotalPages(productPage.getTotalPages());
        productResponse.setLastPage(productPage.isLast());
        log.info("ProductServiceImp => getAllActiveProducts : Out");
        return productResponse;
    }

    @Override
    public ProductResponse getAllProductsByCategory(Long categoryId, Integer pageNumber, Integer pageSize, String sortBy, String sortOrder) {
        log.info("ProductServiceImp => getAllProductsByCategory : In");
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(
                        () -> new ResourceNotFoundException("Category", "categoryId", categoryId));
        Pageable pageDetails = PaginationUtils.createPageRequest(pageNumber, pageSize, sortBy,
                sortOrder, allowedSortFields);
        Page<Product> productPage = productRepository.findAllByCategory(category, pageDetails);
        List<Product> products = productPage.getContent();
        if(products.isEmpty()){
            throw new EcommerceException("Products are not yet created!!!");
        }
        List<ProductDTO> productDTOS = products.stream().map(product -> modelMapper.map(product, ProductDTO.class))
                .collect(Collectors.toList());
        ProductResponse productResponse = new ProductResponse();
        productResponse.setContent(productDTOS);
        productResponse.setPageNumber(productPage.getNumber());
        productResponse.setPageSize(productPage.getSize());
        productResponse.setTotalElements(productPage.getTotalElements());
        productResponse.setTotalPages(productPage.getTotalPages());
        productResponse.setLastPage(productPage.isLast());
        log.info("ProductServiceImp => getAllProductsByCategory : Out");
        return productResponse;
    }

    @Override
    public ProductResponse searchProductByKeyword(String keyword, Integer pageNumber, Integer pageSize, String sortBy, String sortOrder) {
        log.info("ProductServiceImp => searchProductByKeyword : In");
        Pageable pageDetails = PaginationUtils.createPageRequest(pageNumber, pageSize, sortBy,
                sortOrder, allowedSortFields);
        Page<Product> productPage = productRepository.findAllByProductNameLikeIgnoreCase('%' + keyword + '%', pageDetails);
        List<Product> products = productPage.getContent();
        if(products.isEmpty()){
            throw new EcommerceException("Products are not yet created!!!");
        }
        List<ProductDTO> productDTOS = products.stream().map(product -> modelMapper.map(product, ProductDTO.class))
                .collect(Collectors.toList());
        ProductResponse productResponse = new ProductResponse();
        productResponse.setContent(productDTOS);
        productResponse.setPageNumber(productPage.getNumber());
        productResponse.setPageSize(productPage.getSize());
        productResponse.setTotalElements(productPage.getTotalElements());
        productResponse.setTotalPages(productPage.getTotalPages());
        productResponse.setLastPage(productPage.isLast());
        log.info("ProductServiceImp => searchProductByKeyword : Out");
        return productResponse;
    }

    @Override
    public ProductDTO reactivateProduct(Long productId) {
        log.info("ProductServiceImp => reactivateProduct : In");

        Product product = productRepository.findById(productId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Product", "productId", productId));

        var status = product.getStatus();

        if(!product.getSeller().getUserId().equals(authUtil.loggedInUser().getUserId())){
            throw new EcommerceException(
                    "You do not have permission to reactivate this product."
            );
        }

        if (Objects.equals(SystemConstants.INACTIVE, status)) {
            product.setStatus(SystemConstants.ACTIVE);
            product.setLastUpdatedOn(LocalDateTime.now());
            product.setLastUpdatedBy(authUtil.loggedInUser().getUserName());
            product = productRepository.save(product);
        } else if (!Objects.equals(SystemConstants.ACTIVE, status)) {
            throw new EcommerceException(
                    "Cannot reactivate product because its stored status is invalid."
            );
        }

        ProductDTO response = modelMapper.map(product, ProductDTO.class);
        log.info("ProductServiceImp => reactivateProduct : Out");
        return response;
    }
}