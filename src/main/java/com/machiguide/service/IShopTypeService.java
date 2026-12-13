package com.machiguide.service;

import com.machiguide.dto.Result;
import com.machiguide.entity.ShopType;
import com.baomidou.mybatisplus.extension.service.IService;

public interface IShopTypeService extends IService<ShopType> {

    Result queryList();
}
