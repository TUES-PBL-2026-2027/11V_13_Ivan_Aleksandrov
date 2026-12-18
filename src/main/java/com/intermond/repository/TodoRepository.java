package com.intermond.repository;

import com.intermond.domain.Todo;
import com.intermond.domain.User;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface TodoRepository extends Repository<Todo, Integer> {

    @Query("""
            select t from Todo t
            where t.email.user = :user and t.status = com.intermond.domain.TodoStatus.OPEN
            order by t.rank asc nulls last, t.id""")
    List<Todo> findOpenByUser(User user);

    List<Todo> findByEmailUser(User user);

    Optional<Todo> findByIdAndEmailUser(Integer id, User user);

    Todo save(Todo todo);

    void delete(Todo todo);
}
