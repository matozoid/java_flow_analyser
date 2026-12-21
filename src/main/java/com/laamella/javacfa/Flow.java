package com.laamella.javacfa;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.expr.Expression;
import io.vavr.Tuple;
import io.vavr.collection.HashMap;
import io.vavr.collection.List;
import io.vavr.collection.Map;

import static java.util.Objects.requireNonNull;

public class Flow {
    private final Node node;
    private Type type;
    private Flow next;
    private Flow mayBranchTo = null;
    private Expression condition = null;
    private List<String> errors = List.empty();

    public Flow(Node node, Type type, Flow next) {
        this.node = node;
        this.type = requireNonNull(type);
        this.next = next;
    }

    /**
     * @return the JavaParser AST node.
     */
    public Node getNode() {
        return node;
    }

    /**
     * @return the flow that may be branched to, or null if there is no branch.
     */
    public Flow getMayBranchTo() {
        return mayBranchTo;
    }

    /**
     * @return the normally taken flow, or null when the flow ends after this step.
     */
    public Flow getNext() {
        return next;
    }

    /**
     * @return an indication of the kind of flow.
     */
    public Type getType() {
        return type;
    }

    public Flow setNext(Flow next) {
        this.next = next;
        return this;
    }

    public Flow setMayBranchTo(Flow mayBranchTo) {
        this.mayBranchTo = mayBranchTo;
        return this;
    }

    public Flow setType(Type type) {
        this.type = type;
        return this;
    }

    /**
     * @return the errors for this flow node.
     */
    public List<String> getErrors() {
        return errors;
    }

    public Flow addError(String message) {
        this.errors = errors.append(message);
        return this;
    }

    /**
     * @return the errors for all flow nodes.
     */
    public Map<Flow, List<String>> getAllErrors() {
        return new Visitor(this)
                .map(flow -> Tuple.of(flow, flow.getErrors()))
                .foldLeft(HashMap.empty(), HashMap::put);
    }

    /**
     * @return when the node type is CHOICE, this will point to the condition expression, if applicable.
     * When it resolves to true, the branch is taken, else next is taken.
     */
    public Expression getCondition() {
        return condition;
    }

    public Flow setCondition(Expression condition) {
        this.condition = condition;
        return this;
    }

    public enum Type {
        /**
         * A simple step: this flow always goes to the next.
         */
        STEP,
        /**
         * A step that may go to the next, or may branch to another flow.
         */
        CHOICE,
        /**
         * Like STEP, but it is cause by the break statement.
         */
        BREAK,
        /**
         * Like STEP, but it is cause by the continue statement.
         */
        CONTINUE,
        /**
         * The start node, which is the node that the user sent to the analyser.
         */
        START,
        /**
         * Like STEP, but it is cause by the return statement.
         */
        RETURN,
        /**
         * At this point the code throws an exception, which is caught at next.
         */
        THROW,
        /**
         * This flow runs the initialization part of the classic for statement.
         */
        FOR_INITIALIZATION,
        /**
         * This flow runs the update part of the classic for statement.
         */
        FOR_UPDATE
    }
}
