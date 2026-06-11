package site.kuril.infrastructure.dao;

import org.apache.ibatis.annotations.Mapper;
import site.kuril.infrastructure.dao.po.AiUser;

@Mapper
public interface IAiUserDao {

    int insert(AiUser user);

    AiUser queryByUsername(String username);

    AiUser queryById(Long id);
}
