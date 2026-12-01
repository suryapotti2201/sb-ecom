package com.ecommerce.project.service;

import com.ecommerce.project.payload.ProductDTO;
import com.ecommerce.project.response.ProductResponse;

public interface ProductService {
    ProductDTO createProduct(ProductDTO productDto, Long categoryId);

    ProductResponse getAllProducts(Integer pageNumber, Integer pageSize, String sortBy, String sortOrder);

    ProductDTO deleteProduct(Long productId, Boolean validationForLoginUser);

    ProductDTO updateProduct(ProductDTO product, Long productId);

    ProductDTO getProductById(Long productId);

    ProductResponse getAllActiveProducts(Integer pageNumber, Integer pageSize, String sortBy, String sortOrder);

    ProductResponse getAllProductsByCategory(Long categoryId, Integer pageNumber, Integer pageSize, String sortBy, String sortOrder);

    ProductResponse searchProductByKeyword(String keyword, Integer pageNumber, Integer pageSize, String sortBy, String sortOrder);

    ProductDTO reactivateProduct(Long productId);
}
