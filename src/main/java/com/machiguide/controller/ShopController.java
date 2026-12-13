package com.machiguide.controller;


import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.machiguide.dto.Result;
import com.machiguide.entity.Shop;
import com.machiguide.service.IShopService;
import com.machiguide.utils.AdminOnly;
import com.machiguide.utils.SystemConstants;
import org.springframework.web.bind.annotation.*;
import com.machiguide.limiter.annotation.RateLimiter;

import javax.annotation.Resource;

/**
 * <p>
 * Front-end controller
 * </p>
 */
@RestController
@RequestMapping("/shop")
public class ShopController {

    @Resource
    public IShopService shopService;

    /**
     * Query shop information by ID
     * @param id shop ID
     * @return shop details
     */
    @GetMapping("/{id}")
    public Result queryShopById(@PathVariable("id") Long id) {

        return shopService.queryById(id);
    }

    /**
     * Create a new shop
     * @param shop shop data
     * @return shop ID
     */
    @AdminOnly
    @PostMapping
    public Result saveShop(@RequestBody Shop shop) {
        // Save to the database and the GEO index, then return the shop ID
        return shopService.saveShop(shop);
    }

    /**
     * Update shop information
     * @param shop shop data
     * @return no data
     */
    @AdminOnly
    @PutMapping
    public Result updateShop(@RequestBody Shop shop) {
        // Update the database
        return shopService.update(shop);
    }

    /**
     * Query shops by type with pagination
     * @param typeId shop type
     * @param current page number
     * @return list of shops
     */
    @RateLimiter(
            key = "limit:shop:list:",
            window = 10,
            limit = 20,
            message = "Too many requests. Please try again later.",
            type = RateLimiter.LimitType.IP
    )
    @GetMapping("/of/type")
    public Result queryShopByType(
            @RequestParam("typeId") Integer typeId,
            @RequestParam(value = "current", defaultValue = "1") Integer current,
            @RequestParam(value = "x", required = false) Double x,
            @RequestParam(value = "y", required = false) Double y
    ) {
        return shopService.queryShopByType(typeId, current, x, y);
    }

    /**
     * Query shops by name keyword with pagination
     * @param name shop name keyword
     * @param current page number
     * @return list of shops
     */
    @GetMapping("/of/name")
    public Result queryShopByName(
            @RequestParam(value = "name", required = false) String name,
            @RequestParam(value = "current", defaultValue = "1") Integer current
    ) {
        // Query by name keyword with pagination
        Page<Shop> page = shopService.query()
                .like(StrUtil.isNotBlank(name), "name", name)
                .page(new Page<>(current, SystemConstants.MAX_PAGE_SIZE));
        // Return the results
        return Result.ok(page.getRecords());
    }
}
