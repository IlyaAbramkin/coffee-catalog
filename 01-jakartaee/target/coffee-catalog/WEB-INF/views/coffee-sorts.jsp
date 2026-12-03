<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:url var="stylesUrl" value="/styles.css"/>
<!doctype html>
<html lang="ru">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Сорта кофе</title>
    <link rel="stylesheet" href="${stylesUrl}">
</head>
<body>
<%@ include file="navigation.jspf" %>
<h1>Сорта кофе</h1>
<p><a href="${coffeeSortsUrl}?action=add">Добавить сорт кофе</a></p>
<c:if test="${not empty error}">
    <p class="error"><c:out value="${error}"/></p>
</c:if>
<c:choose>
    <c:when test="${empty coffeeSorts}">
        <p>Сортов кофе пока нет.</p>
    </c:when>
    <c:otherwise>
        <table>
            <tr>
                <th>Название</th>
                <th>Регион происхождения</th>
                <th>Обжарка</th>
                <th>Цена</th>
                <th>Остаток, пачек</th>
                <th>Обжарщик</th>
                <th>Действия</th>
            </tr>
            <c:forEach var="coffeeSort" items="${coffeeSorts}">
                <tr>
                    <td><c:out value="${coffeeSort.name}"/></td>
                    <td><c:out value="${coffeeSort.originRegion}"/></td>
                    <td>${coffeeSort.roastLevel.label}</td>
                    <td>${coffeeSort.price}</td>
                    <td>${coffeeSort.stock}</td>
                    <td><c:out value="${coffeeSort.roaster.name}"/></td>
                    <td>
                        <a href="${coffeeSortsUrl}?action=edit&amp;id=${coffeeSort.id}">Редактировать</a>
                        <form class="delete-form" method="post" action="${coffeeSortsUrl}">
                            <input type="hidden" name="action" value="delete">
                            <input type="hidden" name="id" value="${coffeeSort.id}">
                            <button type="submit">Удалить</button>
                        </form>
                    </td>
                </tr>
            </c:forEach>
        </table>
    </c:otherwise>
</c:choose>
</body>
</html>
