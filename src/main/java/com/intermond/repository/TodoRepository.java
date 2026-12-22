package com.intermond.repository;

import com.intermond.domain.Todo;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface TodoRepository extends Repository<Todo, Integer> {

    /** Most urgent first, with everything a list or a sync needs already loaded. */
    @Query("""
            select t from Todo t join fetch t.email left join fetch t.checkedSentIds
            where t.email.user.entraOid = :entraOid and t.status = com.intermond.domain.TodoStatus.OPEN
            order by t.rank asc nulls last, t.id""")
    List<Todo> findOpen(String entraOid);

    /** Closed ones included. */
    @EntityGraph(attributePaths = "email")
    List<Todo> findByEmailUserEntraOid(String entraOid);

    Optional<Todo> findById(Integer id);

    @EntityGraph(attributePaths = "email")
    Optional<Todo> findByIdAndEmailUserEntraOid(Integer id, String entraOid);

    Todo save(Todo todo);
}
