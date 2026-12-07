package com.smartschedule.common;

import com.baomidou.mybatisplus.core.metadata.IPage;
import java.io.Serializable;
import java.util.List;
import lombok.Data;

/** 分页结果 */
@Data
public class PageResult<T> implements Serializable {

  private long total;
  private long current;
  private long size;
  private List<T> records;

  public static <T> PageResult<T> of(IPage<T> page) {
    PageResult<T> result = new PageResult<>();
    result.setTotal(page.getTotal());
    result.setCurrent(page.getCurrent());
    result.setSize(page.getSize());
    result.setRecords(page.getRecords());
    return result;
  }

  public static <T> PageResult<T> of(long total, long current, long size, List<T> records) {
    PageResult<T> result = new PageResult<>();
    result.setTotal(total);
    result.setCurrent(current);
    result.setSize(size);
    result.setRecords(records);
    return result;
  }
}
